package pl.dykszak.ai.agent;

import dev.langchain4j.service.AiServices;
import pl.dykszak.ai.tools.WeatherTools;

public class Service extends AbstractAgent {

    /// Both weather tools now come from the local MCP server, and open-meteo needs no
    /// key, so there is nothing to tell the model about credentials.
    private static final String SYSTEM_MESSAGE = """
            You are a helpful assistant. Answer concisely.
            """;

    private final Assistant assistant;

    public Service() {
        WeatherTools weatherTools = new WeatherTools();
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .systemMessageProvider(memoryId -> SYSTEM_MESSAGE)
                .toolProvider(weatherTools.weatherToolProvider())
                .build();
    }

    @Override
    public String chat(String userMessage) {
        return assistant.chat(userMessage);
    }

    interface Assistant {
        String chat(String userMessage);
    }
}
