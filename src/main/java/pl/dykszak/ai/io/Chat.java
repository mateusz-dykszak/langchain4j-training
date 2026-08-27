package pl.dykszak.ai.io;

import lombok.extern.slf4j.Slf4j;
import org.jline.reader.EndOfFileException;
import org.jline.reader.Highlighter;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.DefaultParser;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
public enum Chat {
    CHAT;

    public static final int CHAT_LINE_HARD_MAX = 200;
    public static final int CHAT_LINE_SOFT_MAX = 190;
    private final BlockingQueue<String> inputQueue = new LinkedBlockingQueue<>();
    private final Terminal terminal;
    private final LineReader reader;
    private volatile boolean running = true;

    Chat() {
        try {
            this.terminal = TerminalBuilder.builder()
                    .system(true)
                    .dumb(true)
                    .build();
            this.reader = LineReaderBuilder.builder()
                    .terminal(terminal)
                    .variable(LineReader.HISTORY_FILE, "cache/history")
                    .option(LineReader.Option.ERASE_LINE_ON_FINISH, true)
                    .parser(new DefaultParser())
                    .highlighter(new Highlighter() {
                        @Override
                        public AttributedString highlight(LineReader reader, String buffer) {
                            return new AttributedStringBuilder()
                                    .style(AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN + AttributedStyle.BRIGHT))
                                    .append(buffer)
                                    .toAttributedString();
                        }

                        @Override
                        public void setErrorPattern(Pattern errorPattern) {
                        }

                        @Override
                        public void setErrorIndex(int errorIndex) {
                        }
                    })
                    .variable(LineReader.SECONDARY_PROMPT_PATTERN, "")
                    .option(LineReader.Option.AUTO_FRESH_LINE, true)
                    .build();
        } catch (IOException e) {
            throw new RuntimeException("Failed to initialize JLine terminal", e);
        }
    }

    public void read() {
        while (running) {
            try {
                String prompt = new AttributedStringBuilder()
                        .style(AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN + AttributedStyle.BRIGHT))
                        .append("> ")
                        .toAnsi();
                String line = reader.readLine(prompt);
                if (line != null) {
                    if (!inputQueue.offer(line)) {
                        printAbove("It seems that all agents are busy. Please try again later.", AttributedStyle.RED);
                    }
                }
            } catch (UserInterruptException | EndOfFileException e) {
                running = false;
                break;
            }
        }
    }

    public void printMessage(String message) {
        printAbove(message, AttributedStyle.WHITE + AttributedStyle.BRIGHT);
    }

    public void printInfo(String message) {
        printAbove(message, AttributedStyle.WHITE);
    }

    private void printAbove(String message, int color) {
        String styledMessage = new AttributedStringBuilder()
                .style(AttributedStyle.DEFAULT.foreground(color))
                .append(message)
                .toAnsi();
        reader.printAbove(styledMessage);
    }

    public void clear() {
        terminal.puts(org.jline.utils.InfoCmp.Capability.clear_screen);
        terminal.flush();
    }

    public String next() throws InterruptedException {
        return inputQueue.take();
    }

    public void stop() {
        running = false;
        try {
            terminal.close();
        } catch (IOException e) {
            log.error("Error closing terminal: {}", e.getMessage());
        }
    }

    public static void print(Object info) {
        printRaw(prepare(info));
    }

    public static void printRaw(String info) {
        Chat.CHAT.printInfo(info);
    }

    public static void print(String agentName, Object info) {
        printRaw(agentName, prepare(info));
    }

    public static void printRaw(String agentName, Object info) {
        printRaw(agentName + " - " + info);
    }

    public static void print(String agentName, String prefix, Object info) {
        print(agentName, prefix + ": " + prepare(info));
    }

    public static void printRaw(String agentName, String prefix, Object info) {
        printRaw(agentName, prefix + ": " + info);
    }

    public static void printShortened(Object info) {
        printRaw(shorten(prepare(info), CHAT_LINE_HARD_MAX, CHAT_LINE_SOFT_MAX));
    }

    public static void printShortened(String agentName, Object info) {
        printRaw(agentName, shorten(prepare(info), CHAT_LINE_HARD_MAX - agentName.length(), CHAT_LINE_SOFT_MAX - agentName.length()));
    }

    public static void printShortened(String agentName, String prefix, Object info) {
        printRaw(agentName, prefix + ": " + shorten(prepare(info), CHAT_LINE_HARD_MAX - prefix.length(), CHAT_LINE_SOFT_MAX - prefix.length()));
    }

    private static String shorten(String text, int hardMax, int softMax) {
        int max = Math.min(hardMax, softMax);
        String flattened = text.replace("\n", "\\n");
        if (max <= 0) {
            return flattened;
        }
        int soft = max - 3;
        return flattened.length() > max
                ? flattened.substring(0, (soft <= 0 ? max : soft)) + "..."
                : flattened;
    }

    public static void printFirstLine(String agentName, String prefix, Object info) {
        printFirstLine(agentName, prefix, prepare(info));
    }

    public static void printFirstLine(String agentName, String prefix, String info) {
        printShortened(agentName, prefix, info.lines().findFirst().orElse("(empty)"));
    }

    public static void printFirstShortened(String agentName, String prefix, List<?> info) {
        printShortened(agentName, prefix, isEmpty(info) ? "(empty)" : info.getFirst());
    }

    public static void printJoined(String agentName, String prefix, Collection<?> info) {
        printRaw(agentName, prefix, isEmpty(info) ? "(empty)" : info.stream().map(Object::toString).collect(Collectors.joining(", ")));
    }

    private static boolean isEmpty(Collection<?> collection) {
        return collection == null || collection.isEmpty();
    }

    private static String prepare(Object info) {
        return info == null ? "(none)" : info.toString().trim();
    }
}
