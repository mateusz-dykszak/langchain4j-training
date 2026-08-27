package pl.dykszak.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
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
/// `Http` and needs no key. The weather itself is not a method here —
/// [#weatherToolProvider()] hands the hosted `open-weather` MCP server's tools straight
/// to `AiServices`, which lists and calls them like any other.
///
/// Nothing is rewritten on the way through. The server asks the model for the
/// OpenWeatherMap `appid` like any other argument, so the key is in the system message,
/// in every model request, and in the log. Everything the model is offered and every
/// call it makes is printed in full, which is the point of this branch.
@Slf4j
public class WeatherTools {

    private static final String MCP_URL = "https://mcp.open-mcp.org/api/server/open-weather@latest/mcp";
    private static final String GEOCODING_URL =
            "https://geocoding-api.open-meteo.com/v1/search?name=%s&count=1&language=en&format=json";

    private final ObjectMapper mapper = new ObjectMapper();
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

    /// The weather half: the MCP server's tools, handed to `AiServices` as they are.
    ///
    /// @return a provider exposing every tool the MCP server offers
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

        mcpClient.listTools().forEach(tool -> {
            log.info("MCP tool offered to the model: {}", tool.toJson());
            Chat.print("mcp", "offered to the model", tool.toJson());
        });

        return McpToolProvider.builder()
                .mcpClients(mcpClient)
                .toolWrapper(WeatherTools::logToolUsage)
                .build();
    }

    /// Wraps the MCP executor to print each call and its result in full.
    ///
    /// @param delegate the executor created by [McpToolProvider]
    /// @return the same executor, logged on the way in and out
    private static ToolExecutor logToolUsage(ToolExecutor delegate) {
        return new ToolExecutor() {
            @Override
            public String execute(ToolExecutionRequest request, Object memoryId) {
                logRequest(request);
                String result = delegate.execute(request, memoryId);
                logResponse(result);
                return result;
            }

            @Override
            public ToolExecutionResult executeWithContext(ToolExecutionRequest request, InvocationContext context) {
                logRequest(request);
                ToolExecutionResult result = delegate.executeWithContext(request, context);
                logResponse(result.resultText());
                return result;
            }
        };
    }

    private static void logRequest(ToolExecutionRequest request) {
        log.info("MCP tool request: {} {}", request.name(), request.arguments());
        Chat.print("mcp", "request " + request.name(), request.arguments());
    }

    private static void logResponse(String result) {
        log.info("MCP tool response: {}", result);
        Chat.print("mcp", "response", result);
    }

    private String error(String message) {
        return "{\"error\": \"" + message + "\"}";
    }
}
