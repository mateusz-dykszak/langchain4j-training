package pl.dykszak.ai.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.service.tool.ToolExecutionResult;
import dev.langchain4j.service.tool.ToolExecutor;
import dev.langchain4j.service.tool.ToolProvider;
import lombok.extern.slf4j.Slf4j;
import pl.dykszak.ai.io.Chat;
import pl.dykszak.ai.utils.Http;
import pl.dykszak.ai.utils.HttpClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// Weather tools in two halves.
///
/// `findCoordinates` is an ordinary [Tool]: it calls open-meteo's geocoding API over
/// `Http` and needs no key. The weather itself is not a method here at all —
/// [#weatherToolProvider()] hands the hosted `open-weather` MCP server's own
/// `getweatherdata` tool to `AiServices`, which lists and calls it like any other tool.
///
/// That server wants an OpenWeatherMap `appid` as a plain tool argument. It is read from
/// `OPENWEATHER_API_KEY` and never shown to the model: [#hideApiKey] drops it from the
/// advertised schema and [#injectApiKey] puts it back as the call goes out.
@Slf4j
public class WeatherTools {

    private static final String MCP_URL = "https://mcp.open-mcp.org/api/server/open-weather@latest/mcp";
    private static final String MCP_WEATHER_TOOL = "getweatherdata";
    private static final String API_KEY_ARGUMENT = "appid";
    private static final String GEOCODING_URL =
            "https://geocoding-api.open-meteo.com/v1/search?name=%s&count=1&language=en&format=json";

    private final ObjectMapper mapper = new ObjectMapper();
    private final String apiKey = System.getenv("OPENWEATHER_API_KEY");
    private final Http http;

    public WeatherTools() {
        this(new Http(new HttpClient()));
    }

    public WeatherTools(Http http) {
        this.http = http;
    }

    /// Resolves a place name to the coordinates the MCP weather tool needs.
    ///
    /// @param location the place the user named
    /// @return JSON with `name`, `country`, `latitude` and `longitude`, or an `error`
    @Tool(name = "findCoordinates", value = "Find the latitude and longitude of a place, as a JSON object. Call this before asking for the weather.")
    public String findCoordinates(@P("The place to locate (e.g., 'Warsaw', 'London, UK')") String location) {
        log.debug("Looking up coordinates for location: {}", location);
        Chat.printShortened("weather", "findCoordinates", location);
        try {
            String url = GEOCODING_URL.formatted(URLEncoder.encode(location, StandardCharsets.UTF_8));
            Http.Response<String> response = http.get(url);
            if (response == null || response.body() == null || response.code() != 200) {
                return error("Failed to contact the geocoding service");
            }

            Map<String, Object> body = mapper.readValue(response.body(), Map.class);
            List<Map<String, Object>> results = (List<Map<String, Object>>) body.get("results");
            if (results == null || results.isEmpty()) {
                return error("Location not found");
            }

            Map<String, Object> first = results.getFirst();
            Map<String, Object> place = new LinkedHashMap<>();
            place.put("name", first.get("name"));
            place.put("country", first.get("country"));
            place.put("latitude", first.get("latitude"));
            place.put("longitude", first.get("longitude"));
            return mapper.writeValueAsString(place);

        } catch (Exception e) {
            log.error("Error looking up coordinates for location: {}", location, e);
            return error("Unexpected error occurred");
        }
    }

    /// The weather half: the MCP server's tools, for `AiServices` to list and call.
    ///
    /// @return a provider exposing `getweatherdata` with the API key argument hidden
    public ToolProvider weatherToolProvider() {
        McpClient mcpClient = DefaultMcpClient.builder()
                .key("open-weather")
                .transport(StreamableHttpMcpTransport.builder()
                        .url(MCP_URL)
                        .timeout(Duration.ofSeconds(30))
                        .logRequests(true)
                        .logResponses(true)
                        .build())
                .build();

        return McpToolProvider.builder()
                .mcpClients(mcpClient)
                .filterToolNames(MCP_WEATHER_TOOL)
                .toolSpecificationMapper((_, tool) -> hideApiKey(noteUnits(tool)))
                .toolWrapper(this::injectApiKey)
                .build();
    }

    /// The server's own description does not say so, but `getweatherdata` reports the
    /// OpenWeatherMap `standard` units, where temperatures are in Kelvin. Say that on the
    /// tool, since the system prompt does not mention the weather at all.
    ///
    /// @param tool the specification as advertised by the MCP server
    /// @return the same tool with the units spelled out in its description
    private static ToolSpecification noteUnits(ToolSpecification tool) {
        return tool.toBuilder()
                .description(tool.description()
                        + " Temperatures are in Kelvin; convert them to Celsius before answering.")
                .build();
    }

    /// Removes `appid` from the schema handed to the model, so the key is never part of
    /// a model request and the model is never asked to invent one.
    ///
    /// @param tool the specification as advertised by the MCP server
    /// @return the same tool without the API key argument
    private static ToolSpecification hideApiKey(ToolSpecification tool) {
        JsonObjectSchema parameters = tool.parameters();
        if (parameters == null || !parameters.properties().containsKey(API_KEY_ARGUMENT)) {
            return tool;
        }

        Map<String, JsonSchemaElement> properties = new LinkedHashMap<>(parameters.properties());
        properties.remove(API_KEY_ARGUMENT);

        List<String> required = parameters.required() == null
                ? List.of()
                : parameters.required().stream().filter(name -> !API_KEY_ARGUMENT.equals(name)).toList();

        return tool.toBuilder()
                .parameters(JsonObjectSchema.builder()
                        .description(parameters.description())
                        .addProperties(properties)
                        .required(required)
                        .additionalProperties(parameters.additionalProperties())
                        .definitions(parameters.definitions())
                        .build())
                .build();
    }

    /// Wraps the MCP executor so every call carries the key the model never saw.
    ///
    /// @param delegate the executor created by [McpToolProvider]
    /// @return an executor that adds `appid` to the arguments first
    private ToolExecutor injectApiKey(ToolExecutor delegate) {
        return new ToolExecutor() {
            @Override
            public String execute(ToolExecutionRequest request, Object memoryId) {
                if (apiKeyMissing()) {
                    return apiKeyError();
                }
                return delegate.execute(withApiKey(request), memoryId);
            }

            @Override
            public ToolExecutionResult executeWithContext(ToolExecutionRequest request, InvocationContext context) {
                if (apiKeyMissing()) {
                    return ToolExecutionResult.builder().resultText(apiKeyError()).build();
                }
                return delegate.executeWithContext(withApiKey(request), context);
            }
        };
    }

    /// @param request the tool call as produced by the model, without `appid`
    /// @return the same call with the OpenWeatherMap key added to its arguments
    private ToolExecutionRequest withApiKey(ToolExecutionRequest request) {
        Chat.printShortened("weather", request.name(), request.arguments());
        try {
            String arguments = request.arguments();
            ObjectNode node = arguments == null || arguments.isBlank()
                    ? mapper.createObjectNode()
                    : (ObjectNode) mapper.readTree(arguments);
            node.put(API_KEY_ARGUMENT, apiKey);
            return request.toBuilder().arguments(mapper.writeValueAsString(node)).build();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot read tool arguments: " + request.arguments(), e);
        }
    }

    private boolean apiKeyMissing() {
        return apiKey == null || apiKey.isBlank();
    }

    private String apiKeyError() {
        log.error("Cannot call {}: OPENWEATHER_API_KEY is not set", MCP_WEATHER_TOOL);
        return error("OPENWEATHER_API_KEY environment variable is not set");
    }

    private String error(String message) {
        return "{\"error\": \"" + message + "\"}";
    }
}
