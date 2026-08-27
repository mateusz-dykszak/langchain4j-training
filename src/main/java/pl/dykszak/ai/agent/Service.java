package pl.dykszak.ai.agent;

import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;

public class Service extends AbstractAgent {

    private final Assistant assistant;

    public Service() {
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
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
