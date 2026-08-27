package pl.dykszak.ai.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.community.mcp.server.McpServer;
import dev.langchain4j.mcp.protocol.McpImplementation;
import dev.langchain4j.mcp.protocol.McpJsonRpcMessage;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

/// Long-lived MCP server: [WeatherTools] over JSON-RPC on `http://localhost:8081/mcp`.
///
/// Start it once and leave it running; the chat connects to it over streamable HTTP.
/// `McpServer` does the protocol — one `handle` call per JSON-RPC message — and the JDK's
/// own [HttpServer] carries it, so there is no web framework here.
@Slf4j
public class WeatherMcpServer {

    private static final int PORT = 8081;
    private static final String PATH = "/mcp";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final McpServer SERVER = new McpServer(List.of(new WeatherTools()), serverInfo());

    public static void main(String[] args) throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress(PORT), 0);
        http.createContext(PATH, WeatherMcpServer::handle);
        http.start();
        log.info("Weather MCP server listening on http://localhost:{}{}", PORT, PATH);
    }

    /// One JSON-RPC message in, at most one out.
    ///
    /// Notifications have no response, and the client is told so with `202 Accepted`.
    private static void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            JsonNode request = MAPPER.readTree(exchange.getRequestBody());
            McpJsonRpcMessage response = SERVER.handle(request);
            if (response == null) {
                exchange.sendResponseHeaders(202, -1);
                return;
            }

            byte[] body = MAPPER.writeValueAsBytes(response);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);

        } catch (Exception e) {
            log.error("Failed to handle an MCP request", e);
            byte[] body = "Failed to handle the request".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    private static McpImplementation serverInfo() {
        McpImplementation serverInfo = new McpImplementation();
        serverInfo.setName("weather-mcp");
        serverInfo.setVersion("1.0.0");
        return serverInfo;
    }
}
