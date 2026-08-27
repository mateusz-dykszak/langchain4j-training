package pl.dykszak.ai.tools;

import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.service.tool.ToolProvider;

/// Both weather tools, taken from the local `weather-mcp` server.
///
/// Nothing is a [dev.langchain4j.agent.tool.Tool] method here any more. `findCoordinates`
/// and `getWeather` both live in `weather-mcp`, and [#weatherToolProvider()] hands them to
/// `AiServices`, which lists and calls them like any other tool.
///
/// The server runs on its own — start it with `./weather-mcp/run.sh` and leave it up. Both
/// tools reach open-meteo, which needs no key, so nothing has to be smuggled through the
/// model any more.
public class WeatherTools {

    private static final String MCP_URL = "http://localhost:8081/mcp";

    /// The `weather-mcp` server's tools, handed to `AiServices` as they are.
    ///
    /// @return a provider exposing every tool the local MCP server offers
    public ToolProvider weatherToolProvider() {
        McpClient mcpClient = DefaultMcpClient.builder()
                .key("weather-mcp")
                .transport(StreamableHttpMcpTransport.builder()
                        .url(MCP_URL)
                        .build())
                .build();

        return McpToolProvider.builder()
                .mcpClients(mcpClient)
                .build();
    }
}
