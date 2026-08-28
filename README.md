# langchain4j-training

A small terminal chat: each line you type is sent to a LangChain4j OpenAI service, and the reply is printed back.

LangChain4j code lives in `src/main/java/pl/dykszak/ai/agent/`. On this branch `Main` runs `ConditionalAgent`, a last-minute trip planner that classifies your message and routes it to one of three agents; `SequentialAgent` is the two-step sequence it grew from, and `Service` the single assistant before that. `AbstractAgent` in the same package provides the shared model and chat memory; `Main` and `Chat` are only the terminal loop.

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

## The trip planner

`ConditionalAgent` is a last-minute trip advisor: it plans a trip of a few days that starts tomorrow, and nothing else. Every message first goes to a classifier, and an `AgenticServices.conditionalBuilder()` router sends it on from there.

| `classification` | Branch | What it does |
| --- | --- | --- |
| `WRONG_TOPIC` | `TopicGuide` | Answers small talk in one line, then says formally what this service is for and asks for destinations or a kind of trip. Nothing off topic is ever answered on its merits. |
| `MISSING_TARGETS` | `TargetPrompter` | Asks for at least an area or a type of trip — city break, beach, mountains — with options that fit the season and any public holiday near the start date. |
| `OK` | `WeatherScout` → `UnitConverter` | Checks the weather and answers. |

The `OK` branch is a sequence of its own:

| Step | Agent | Reads | Writes |
| --- | --- | --- | --- |
| 1 | `WeatherScout` — `currentDate` plus both MCP weather tools, chat memory included | `userMessage` | `draft` |
| 2 | `UnitConverter` — no memory, no tools | `draft` | `response` |

The scout uses the cities you named, or picks three to five itself when you only gave a criterion ("a beach trip starting tomorrow"), calls `findCoordinates` and `getWeather` for each, and recommends one. **If the forecasts are close it says exactly that — the weather will be fine in all of them — and picks no winner.** The converter then rewrites anything imperial into metric; open-meteo already answers in Celsius, so it usually has nothing to do here.

It has to be a nested sequence rather than two agents in one branch: every agent of a matching branch goes into one call, and a call holding several agents is dispatched **in parallel** — the converter would run beside the scout instead of after it.

`DateTools.currentDate` is the one local tool left in this project. The model cannot know what day it is, and the season, the holidays and the days the forecast has to cover all follow from that.

Memory is split. The classifier keeps its own, holding your lines and the labels it produced, so a bare `Spain` after "which area?" still classifies as `OK`. The three answering agents share one memory — the conversation you see. `/clear` empties both.

A listener prints what each agent produced, so the routing is visible above the reply:

```
classify - output: MISSING_TARGETS
askForTargets - output: Great — since you're leaving tomorrow (Sat 29 Aug 2026) for 3 days, would you prefer a ...
```

```
classify - output: OK
date - currentDate: Today is Friday, 2026-08-28. A trip starting the next day starts on Saturday, 2026-08-29.
pickDestination - output: **Barcelona:** 29/08-31/08: ~28.7-30 °C highs, 0 mm rain. **Nice:** ...
convert - output: **Barcelona:** 29/08-31/08: ~28.7-30 °C highs, 0 mm rain. **Nice:** ...
```

The `OK` branch needs the weather MCP server up — see [Weather](#weather). The other two branches do not touch it.

## The agentic sequence it grew from

`SequentialAgent` (on this branch, no longer wired into `Main`) is the same idea with no routing: a sequence built by `AgenticServices.sequenceBuilder` that runs `Responder` — the `Service` assistant, weather tools and chat memory included, writing `draft` — into the same `UnitConverter`. Both steps carry a system message with the rules and a short user message with only the command and the placeholder they read.
