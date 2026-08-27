# AGENTS.md

Guidance for agents working in this repository. This project is a small LangChain4j training sandbox, not the full agentic app.

## What this project is

A terminal chat that reads a line, sends it to a LangChain4j service, and prints the reply. It was distilled from `/home/mad/workspace/aidevs/agentic` so later work can grow into an agentic solution **without** that project's factory hierarchy, scope keys, or dependency injection.

Keep it that way:

- **AI lives in `pl.dykszak.ai.agent`.** Trainees edit `Service`. It owns the nested `Assistant` interface and how the service is built. `AbstractAgent` holds the shared model, chat memory, and model listener as `protected` members for implementations; it reads `OPENAI_API_KEY` itself. When the simple `AiServices` chatbot is replaced with something agentic, that replacement still belongs in `Service` (or another `AbstractAgent` subclass). Do not add `*Factory` classes, an `ApplicationContext`, or injected services.
- **`Main` and `Chat` are glue.** `Main` is the terminal loop (`/exit`, `/clear`, error fallback, printing the reply). It checks that `OPENAI_API_KEY` is set, then constructs `new Service()`. Do not put LangChain4j types there. Keep `pl.dykszak.ai.io.Chat` as the helper that reads input and prints both replies and log lines above the prompt. Do not switch to `System.out` / `System.err` for user-visible output — that fights JLine.
- **No DI, no extra layers.** Construct the assistant in `Service` using `model` and `chatMemory` from `AbstractAgent`. New types only when the user asks, or when a piece is clearly not AI orchestration.

## Project root

Root is `/home/mad/workspace/aidevs/langchain4j-training`. Stay inside it.

The original agentic app is a sibling at `/home/mad/workspace/aidevs/agentic`. `Chat` was copied from there. Look at that repo only as a reference for LangChain4j / JLine behaviour — do not copy its agent factories, `P2PPlanner` wiring, or scope-key machinery into this project.

LangChain4j sources live at `/home/mad/workspace/langchain4j` (not linked into this repo). Use that tree when you need framework internals.

## Layout

```
src/main/java/pl/dykszak/ai/
├── Main.java                 # entry and chat loop — glue only
├── agent/
│   ├── AbstractAgent.java    # shared model, memory, listener (protected for subclasses)
│   └── Service.java          # Assistant AiServices implementation + weather MCP client (edit this)
└── io/Chat.java              # JLine terminal: read lines, print replies and log lines
src/main/resources/log4j2.xml
run.sh                        # quiet package, load .env, run target/chat.jar
mvnw.sh                       # Maven wrapper with JAVA_HOME/PATH for non-interactive shells
weather-mcp/                  # separate Maven stdio MCP server (own pom, run.sh)
```

`Main.processUserMessage` is the only request path:

1. Ignore blank input.
2. `/exit` prints goodbye and stops.
3. `/clear` calls `agent.clear()` and clears the screen.
4. Anything else goes to `agent.chat(...)`; the return value is printed with `chat.printMessage`.

CLI args, if present, are joined into one message and processed without starting the interactive loop.

## Chat helper

Use `Chat` for everything the user should see:

| Method | Use for |
| --- | --- |
| `chat.printMessage(...)` | The assistant's reply (bright) |
| `chat.printInfo(...)` | Status lines (`Chat started`, `Chat cleared`) |
| `Chat.print` / `Chat.printRaw` / `Chat.printShortened` / `Chat.printFirstLine` / `Chat.printJoined` | Log-style lines above the prompt (model requests, tool results, agent names) |

`ChatLoggingListener` in `AbstractAgent` is the pattern: model traffic is shortened onto the terminal via `Chat.printShortened`, while Log4j writes the full record to `log/app.log`.

Do **not** add a Log4j Console appender. It will interleave with JLine's prompt.

## Commands

Java 26, Maven 3.9.x via `./mvnw.sh`. `mvn`/`java` come from SDKMAN and are missing in non-interactive shells unless you use `./mvnw.sh` or `./run.sh`.

Always wrap Maven in `timeout`:

```bash
timeout 600 ./mvnw.sh -q package -DskipTests   # produces target/chat.jar
timeout 600 ./mvnw.sh -q compile
```

Run the app with `./run.sh` (always packages quietly, loads `.env` then `../.env` for `OPENAI_API_KEY`):

```bash
./run.sh                 # build and start the interactive chat
./run.sh "hello"         # one-shot message, then exit
```

Maven output is written to `log/build.log` and printed only if the build fails.

The weather MCP stdio server is a separate Maven project (not a module of this POM). Build and start it with `./weather-mcp/run.sh`. stdout is the JSON-RPC protocol — do not print there.

Do not source `.env` for compile-only runs. The jar needs `OPENAI_API_KEY` at runtime; `run.sh` already exports it.

There is no `./test.sh` yet. If tests are added:

- `*Test.java` — deterministic, no network, no live model calls; safe to run.
- `*IT.java` — live APIs; run only when the user asks and supplies credentials.

Until `./test.sh` exists, use `timeout 600 ./mvnw.sh -q test -Dtest='*Test'`.

## Models and dependencies

- LangChain4j **1.18.0** (`langchain4j`, `langchain4j-open-ai`, `langchain4j-agentic`, `langchain4j-mcp` already on the classpath).
- Chat model: OpenAI `gpt-5.4-nano` via `OPENAI_API_KEY`.
- **This is the `training_mcp_test` branch: the deliberately naive version, kept for comparison with `training_mcp`.** Nothing is rewritten between the MCP server and the model.
- `WeatherTools` is two halves. `findCoordinates` is an ordinary `@Tool` calling open-meteo's keyless geocoding API over `Http`. There is no weather method: `weatherToolProvider()` returns an `McpToolProvider` over a `DefaultMcpClient` (`StreamableHttpMcpTransport`) to the hosted `open-weather` server, and `AiServices` lists and calls that server's tools itself. `Service` wires both — `.tools(weatherTools)` and `.toolProvider(weatherTools.weatherToolProvider())`.
- The server asks the model for the OpenWeatherMap `appid` as an ordinary required argument, so `Service` puts the key in the system message and the model passes it on. The key therefore reaches OpenAI on every request and `log/app.log`. `toolWrapper` here does nothing but log; every tool offered, every call, and every result is printed in full so the traffic is visible.
- `langchain4j-agentic` is present so an agentic replacement can be written without a POM change. Do not pull in `langchain4j-agentic-patterns` or the agentic app's custom activation/scope stack unless the user asks.

## Javadoc

New doc comments (and substantial rewrites) are Markdown doc comments (JEP 467, `///`), not `/** ... */`.

- `///` on every line, including blank separator lines.
- Markdown, not HTML: `` `code` ``, `[Type#member()]`, `**bold**`, `-` bullets.
- Block tags (`@param`, `@return`, `@throws`) say what the value means; do not restate the type.
- Continuation lines of a block tag: indent by at most two spaces.

## Style

- Do not add README or other markdown the user did not ask for. This file is the exception.
- Do not expand into REST, PicoCLI, reports, tools registries, or memory stores unless asked.
- Match existing code: Lombok `@Slf4j` on glue, virtual threads for `chat::read`, nested types in `Service` for the assistant.
