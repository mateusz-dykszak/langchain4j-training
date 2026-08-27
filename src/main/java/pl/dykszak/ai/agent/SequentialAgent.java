package pl.dykszak.ai.agent;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.observability.AgentResponse;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import pl.dykszak.ai.io.Chat;
import pl.dykszak.ai.tools.WeatherTools;

public class SequentialAgent extends AbstractAgent {

    private final Assistant assistant;

    public SequentialAgent() {
        WeatherTools weatherTools = new WeatherTools();

        Responder responder = AgenticServices.agentBuilder(Responder.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .toolProvider(weatherTools.weatherToolProvider())
                .outputKey("draft")
                .build();

        UnitConverter converter = AgenticServices.agentBuilder(UnitConverter.class)
                .chatModel(model)
                .outputKey("response")
                .build();

        this.assistant = AgenticServices.sequenceBuilder(Assistant.class)
                .subAgents(responder, converter)
                .outputKey("response")
                .listener(new StepLoggingListener())
                .build();
    }

    @Override
    public String chat(String userMessage) {
        return assistant.chat(userMessage);
    }

    public interface Responder {

        @SystemMessage("""
                You are a helpful assistant. Answer concisely.
                """)
        @UserMessage("{{userMessage}}")
        @Agent(description = "Answer the user's question", outputKey = "draft")
        String respond(@V("userMessage") String userMessage);
    }

    public interface UnitConverter {

        @SystemMessage("""
                You rewrite a text so that every quantity is in European (metric) units:
                Celsius, millimetres/metres/kilometres, grams/kilograms, litres, hPa, m/s,
                and the 24-hour clock. Convert Kelvin, Fahrenheit, miles, yards, feet,
                inches, pounds, ounces, gallons, inHg and mph. Round to a sensible precision.
                
                Change nothing else. Keep the wording, the tone, the language and the
                formatting exactly as they are. Do not summarise, explain or comment. If
                every quantity is already metric, return the text completely unchanged.

                Return only the resulting text.
                """)
        @UserMessage("""
                Rewrite the draft in metric units:
                <draft>{{draft}}</draft>
                """)
        @Agent(description = "Convert every quantity in a text to European (metric) units", outputKey = "response")
        String convert(@V("draft") String draft);
    }

    public interface Assistant {

        @Agent
        String chat(@V("userMessage") String userMessage);
    }

    private static final class StepLoggingListener implements AgentListener {

        @Override
        public void afterAgentInvocation(AgentResponse agentResponse) {
            Chat.printShortened(agentResponse.agentName(), "output", agentResponse.output());
        }

        @Override
        public boolean inheritedBySubagents() {
            return true;
        }
    }
}
