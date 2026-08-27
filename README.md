# langchain4j-training

A small terminal chat: each line you type is sent to a LangChain4j OpenAI service, and the reply is printed back.

LangChain4j code lives in `src/main/java/pl/dykszak/ai/agent/Service.java`. That is the file to edit for prompts, tools, or an agentic solution. `AbstractAgent` in the same package provides the shared model and chat memory; `Main` and `Chat` are only the terminal loop.

## Requirements

- **Java 26** (SDKMAN `java` / `JAVA_HOME` is fine; `./mvnw.sh` and `./run.sh` set this up)
- An **OpenAI API key**

## Configuration

The app reads `OPENAI_API_KEY` from the environment. `./run.sh` loads it from a dotenv file, first match wins:

1. `.env` in this directory
2. `../.env` (parent folder)

Example `.env`:

```
OPENAI_API_KEY=sk-...
```

The weather tools need no key of their own: the local MCP server calls open-meteo, which is keyless.

`.env` is gitignored. If neither file exists, export the variable yourself before running.

The model is `gpt-5.4-nano`. Without a key the process exits with:

```
ERROR: OPENAI_API_KEY environment variable is not set.
```

## Run

`./run.sh` always packages first (Maven `-q`, output in `log/build.log`) and then starts the chat:

```bash
./run.sh
```

Weather questions need the MCP server up in another terminal — see [Weather](#weather).

One-shot message (no prompt loop):

```bash
./run.sh "What is LangChain4j?"
```

In the chat:

| Command | Effect |
| --- | --- |
| a normal line | sent to the model; reply printed |
| `/clear` | reset conversation memory and the screen |
| `/exit` | quit |

Logs go to `log/app.log`, not the terminal.

## Weather

`WeatherTools` answers a weather question in two steps, and neither of them is a method here:

| Tool | Comes from | Goes to | Key needed |
| --- | --- | --- | --- |
| `findCoordinates` | the local `weather-mcp` server | open-meteo geocoding | no |
| `getWeather` | the local `weather-mcp` server | open-meteo forecast | no |

Both are the MCP server's own tools: `WeatherTools.weatherToolProvider()` hands them to `AiServices`, which lists and calls them like any other.

The server is the separate Maven project in `weather-mcp/`. Start it once, in its own terminal, and leave it running:

```bash
./weather-mcp/run.sh
```

It serves JSON-RPC on `http://localhost:8081/mcp`, and `StreamableHttpMcpTransport` connects to it — the same client code as for a hosted server, with a local URL.

Both tools reach open-meteo, which is keyless, so no credentials travel through the model. `getWeather` returns current conditions **and** a daily forecast, in **Celsius**.

The MCP tools are passed through untouched. Two sibling branches vary that against the hosted `open-weather` server they replaced: `training_mcp_with_logs` adds full logging of every tool offered, every call and every result, and `training_mcp_secure` keeps an API key out of the tool schema.
