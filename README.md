# langchain4j-training

A small terminal chat: each line you type is sent to a LangChain4j OpenAI service, and the reply is printed back.

LangChain4j code lives in `src/main/java/pl/dykszak/ai/agent/Service.java`. That is the file to edit for prompts, tools, or an agentic solution. `AbstractAgent` in the same package provides the shared model and chat memory; `Main` and `Chat` are only the terminal loop.

## Requirements

- **Java 26** (SDKMAN `java` / `JAVA_HOME` is fine; `./mvnw.sh` and `./run.sh` set this up)
- An **OpenAI API key**
- An **OpenWeatherMap API key**, for the weather tool

## Configuration

The app reads `OPENAI_API_KEY` and `OPENWEATHER_API_KEY` from the environment. `./run.sh` loads them from a dotenv file, first match wins:

1. `.env` in this directory
2. `../.env` (parent folder)

Example `.env`:

```
OPENAI_API_KEY=sk-...
OPENWEATHER_API_KEY=...
```

`OPENWEATHER_API_KEY` is a free key from [openweathermap.org](https://home.openweathermap.org/api_keys). On this branch it **is** sent to the model: the MCP server asks for it as an ordinary tool argument, so `Service` puts it in the system message and the model passes it along. Use a throwaway key.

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

`WeatherTools` answers a weather question in two steps:

| Tool | Comes from | Goes to | Key needed |
| --- | --- | --- | --- |
| `findCoordinates` | a `@Tool` method | open-meteo geocoding, over plain HTTP | no |
| `getweatherdata` | the MCP server itself | the hosted [`open-weather` MCP server](https://www.open-mcp.org/servers/open-weather), over streamable HTTP | yes |

Only the first is written as a method. The second is the MCP server's own tool: `WeatherTools.weatherToolProvider()` hands it to `AiServices`, which lists and calls it like any other.

This branch (`training_mcp_test`) passes the MCP tools through untouched, and logs every tool offered, every call and every result in full, so you can see exactly what the model is given. `training_mcp` is the same thing with the key kept out of the schema.

The MCP server wraps OpenWeatherMap, which is why a key appears here and did not before — the old direct call used open-meteo, which is keyless. There is nothing to install: the server is hosted, so no local process is started.

Its one tool takes a latitude and longitude, hence the geocoding step, and returns **current conditions only** — no forecast — with temperatures in **Kelvin**.
