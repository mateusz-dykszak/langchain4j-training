package pl.dykszak.ai.agent;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.openai.OpenAiChatModel;
import pl.dykszak.ai.io.Chat;

import java.util.List;

/// Shared LangChain4j wiring for training implementations.
///
/// Subclasses get a chat `model` and `chatMemory`. Put the assistant (or later an
/// agentic solution) in a subclass such as [Service]. Use `Chat.printShortened`
/// (and the other `Chat.print*` helpers) for log lines that should appear in the
/// terminal.
public abstract class AbstractAgent {

    protected final ChatMemory chatMemory = MessageWindowChatMemory.withMaxMessages(20);
    protected final ChatModel model;

    protected AbstractAgent() {
        this.model = OpenAiChatModel.builder()
                .apiKey(System.getenv("OPENAI_API_KEY"))
                .modelName("gpt-5.4-nano")
                .listeners(List.of(new ChatLoggingListener()))
                .build();
    }

    /// @param userMessage the trimmed line from the terminal
    /// @return the model's reply, or `null`/blank if it produced nothing
    public abstract String chat(String userMessage);

    /// Drop conversation history so the next `chat` call starts a new turn.
    public void clear() {
        chatMemory.clear();
    }

    protected static final class ChatLoggingListener implements ChatModelListener {
        @Override
        public void onRequest(ChatModelRequestContext requestContext) {
            ChatMessage last = requestContext.chatRequest().messages().getLast();
            if (last instanceof UserMessage userMessage) {
                Chat.printShortened("model", "user", userMessage.singleText());
            }
        }

        @Override
        public void onResponse(ChatModelResponseContext responseContext) {
            AiMessage aiMessage = responseContext.chatResponse().aiMessage();
            Chat.printShortened("model", "response", aiMessage.text());
        }
    }
}
