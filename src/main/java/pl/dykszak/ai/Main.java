package pl.dykszak.ai;

import lombok.extern.slf4j.Slf4j;
import pl.dykszak.ai.agent.AbstractAgent;
import pl.dykszak.ai.agent.ConditionalAgent;
import pl.dykszak.ai.io.Chat;

import java.util.concurrent.ExecutorService;

import static java.lang.Thread.currentThread;
import static java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor;

/// Terminal glue: read a line, hand it to [AbstractAgent], print the reply.
///
/// LangChain4j work belongs in `Service` (and `AbstractAgent`), not here.
@Slf4j
public class Main {

    private final ExecutorService executorService = newVirtualThreadPerTaskExecutor();
    private final Chat chat = Chat.CHAT;
    private final AbstractAgent agent;
    private volatile boolean running = true;

    public static void main(String[] args) {
        String apiKey = System.getenv("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            System.err.println("ERROR: OPENAI_API_KEY environment variable is not set.");
            System.exit(1);
        }
        new Main().run(args);
    }

    Main() {
        this.agent = new ConditionalAgent();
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
            agent.clear();
            chat.clear();
            chat.printInfo("Chat cleared.");
            return;
        }

        String message;
        try {
            message = agent.chat(trimmed);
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
}
