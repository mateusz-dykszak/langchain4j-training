package pl.dykszak.ai.agent;

import dev.langchain4j.service.AiServices;
import pl.dykszak.ai.tools.WeatherTools;

public class Service extends AbstractAgent {

    /// Nothing rewrites the MCP tool call any more, so the model has to be told the
    /// OpenWeatherMap key and trusted to pass it on. It travels to OpenAI with every
    /// single request, and lands in `log/app.log`.
    private static final String SYSTEM_MESSAGE = """
            You are a helpful assistant. Answer concisely.
            When you call getweatherdata, pass appid=%s.
            """;

    private final Assistant assistant;

    public Service() {
        WeatherTools weatherTools = new WeatherTools();
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .systemMessageProvider(memoryId -> SYSTEM_MESSAGE.formatted(System.getenv("OPENWEATHER_API_KEY")))
                .tools(weatherTools)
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
