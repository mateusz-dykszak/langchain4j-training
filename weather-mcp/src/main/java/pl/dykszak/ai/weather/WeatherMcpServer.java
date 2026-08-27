package pl.dykszak.ai.weather;

import dev.langchain4j.community.mcp.server.McpServer;
import dev.langchain4j.community.mcp.server.transport.StdioMcpServerTransport;
import dev.langchain4j.mcp.protocol.McpImplementation;

import java.util.List;

/// Stdio MCP server that exposes [WeatherTools] over JSON-RPC.
///
/// `StdioMcpServerTransport` writes the protocol to stdout. Logging must go to
/// stderr or a file — see `log4j2.xml`.
public class WeatherMcpServer {

    public static void main(String[] args) throws Exception {
        McpImplementation serverInfo = new McpImplementation();
        serverInfo.setName("weather-mcp");
        serverInfo.setVersion("1.0.0");

        McpServer server = new McpServer(List.of(new WeatherTools()), serverInfo);
        StdioMcpServerTransport transport = new StdioMcpServerTransport(System.in, System.out, server);
        transport.awaitClose();
    }
}
