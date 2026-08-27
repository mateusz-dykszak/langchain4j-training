package pl.dykszak.ai;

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
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import lombok.extern.slf4j.Slf4j;
import pl.dykszak.ai.io.Chat;

import java.util.List;
import java.util.concurrent.ExecutorService;

import static java.lang.Thread.currentThread;
import static java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor;

/// Terminal chat that forwards each line to a LangChain4j AI service and prints the reply.
///
/// The `Assistant` interface is the only AI surface. Replace it later with an agentic
/// solution — still in this class, with no factories or injected services.
@Slf4j
public class Main {

    private final ExecutorService executorService = newVirtualThreadPerTaskExecutor();
    private final Chat chat = Chat.CHAT;
    private final ChatMemory chatMemory = MessageWindowChatMemory.withMaxMessages(20);
    private final Assistant assistant;
    private volatile boolean running = true;

    public static void main(String[] args) {
        String apiKey = System.getenv("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            System.err.println("ERROR: OPENAI_API_KEY environment variable is not set.");
            System.exit(1);
        }
        new Main(apiKey).run(args);
    }

    Main(String apiKey) {
        ChatModel model = OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName("gpt-5.4-nano")
                .listeners(List.of(new ChatLoggingListener()))
                .build();
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .build();
    }

    void run(String[] args) {
        if (args.length > 0) {
            processUserMessage(String.join(" ", args));
            return;
        }
        start();
    }

    void start() {
        chat.clear();
        chat.printInfo("Chat started. Type a message, '/clear' to reset, or '/exit' to quit.");
        executorService.submit(chat::read);
        try {
            loop();
        } finally {
            executorService.shutdown();
        }
    }

    private void loop() {
        while (running) {
            try {
                processUserMessage(chat.next());
            } catch (InterruptedException e) {
                currentThread().interrupt();
                stop();
                log.error("Chat interrupted: {}", e.getMessage(), e);
            }
        }
    }

    void processUserMessage(String userMessage) {
        String trimmed = userMessage.trim();
        if (trimmed.isBlank()) {
            return;
        }
        log.info("Received request: {}", trimmed);
        if ("/exit".equalsIgnoreCase(trimmed)) {
            chat.printMessage("Goodbye!");
            stop();
            return;
        }
        if ("/clear".equalsIgnoreCase(trimmed)) {
            chatMemory.clear();
            chat.clear();
            chat.printInfo("Chat cleared.");
            return;
        }

        String message;
        try {
            message = assistant.chat(trimmed);
        } catch (Exception e) {
            log.error("Error processing user message: {}", trimmed, e);
            message = "I'm sorry, I encountered some problems processing your command. Please try again later.";
        }
        if (message == null || message.isBlank()) {
            message = "I'm sorry, I seems I don't know how to help you with that.";
        }
        log.info("Generated response: {}", message);
        chat.printMessage(message);
    }

    private void stop() {
        running = false;
        chat.stop();
    }

    /// Swap this interface (and how `assistant` is built) when the simple service
    /// is replaced with an agentic solution.
    interface Assistant {
        @SystemMessage("You are a helpful assistant. Answer concisely.")
        String chat(String userMessage);
    }

    private static final class ChatLoggingListener implements ChatModelListener {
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
