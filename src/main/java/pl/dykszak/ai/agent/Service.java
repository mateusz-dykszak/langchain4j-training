package pl.dykszak.ai.agent;

import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import pl.dykszak.ai.tools.WeatherTools;

public class Service extends AbstractAgent {

    private final Assistant assistant;

    public Service() {
        WeatherTools weatherTools = new WeatherTools();
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .tools(weatherTools)
                .toolProvider(weatherTools.weatherToolProvider())
                .build();
    }

    @Override
    public String chat(String userMessage) {
        return assistant.chat(userMessage);
    }

    interface Assistant {
        @SystemMessage("You are a helpful assistant. Answer concisely.")
        String chat(String userMessage);
    }
}
