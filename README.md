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

`.env` is gitignored. If neither file exists, export the variable yourself before running.

The model is `gpt-5.4-nano`. Without a key the process exits with:

```
ERROR: OPENAI_API_KEY environment variable is not set.
```

## Run

Interactive chat (build the jar, then start):

```bash
./run.sh -b
```

If `target/chat.jar` already exists:

```bash
./run.sh
```

One-shot message (no prompt loop):

```bash
./run.sh -b "What is LangChain4j?"
```

In the chat:

| Command | Effect |
| --- | --- |
| a normal line | sent to the model; reply printed |
| `/clear` | reset conversation memory and the screen |
| `/exit` | quit |

Logs go to `log/app.log`, not the terminal.
