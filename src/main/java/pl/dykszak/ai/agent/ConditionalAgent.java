package pl.dykszak.ai.agent;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.UntypedAgent;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.observability.AgentResponse;
import dev.langchain4j.agentic.scope.AgenticScope;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import pl.dykszak.ai.io.Chat;
import pl.dykszak.ai.tools.DateTools;
import pl.dykszak.ai.tools.WeatherTools;

public class ConditionalAgent extends AbstractAgent {

    private final ChatMemory classifierMemory = MessageWindowChatMemory.withMaxMessages(20);
    private final Assistant assistant;

    public ConditionalAgent() {
        DateTools dateTools = new DateTools();
        WeatherTools weatherTools = new WeatherTools();

        Classifier classifier = AgenticServices.agentBuilder(Classifier.class)
                .chatModel(model)
                .chatMemory(classifierMemory)
                .outputKey("classification")
                .build();

        TopicGuide guide = AgenticServices.agentBuilder(TopicGuide.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .outputKey("response")
                .build();

        TargetPrompter prompter = AgenticServices.agentBuilder(TargetPrompter.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .tools(dateTools)
                .outputKey("response")
                .build();

        WeatherScout scout = AgenticServices.agentBuilder(WeatherScout.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .tools(dateTools)
                .toolProvider(weatherTools.weatherToolProvider())
                .outputKey("draft")
                .build();

        UnitConverter converter = AgenticServices.agentBuilder(UnitConverter.class)
                .chatModel(model)
                .outputKey("response")
                .build();

        UntypedAgent tripPlanner = AgenticServices.sequenceBuilder()
                .name("plan")
                .subAgents(scout, converter)
                .outputKey("response")
                .build();

        UntypedAgent router = AgenticServices.conditionalBuilder()
                .name("route")
                .subAgents("off topic or small talk",
                        agenticScope -> classification(agenticScope) == Classification.WRONG_TOPIC, guide)
                .subAgents("no destination and no trip type",
                        agenticScope -> classification(agenticScope) == Classification.MISSING_TARGETS, prompter)
                .subAgents("destination or criteria given",
                        agenticScope -> classification(agenticScope) == Classification.OK, tripPlanner)
                .build();

        this.assistant = AgenticServices.sequenceBuilder(Assistant.class)
                .subAgents(classifier, router)
                .outputKey("response")
                .listener(new StepLoggingListener())
                .build();
    }

    @Override
    public String chat(String userMessage) {
        return assistant.chat(userMessage);
    }

    @Override
    public void clear() {
        super.clear();
        classifierMemory.clear();
    }

    /// The branch to take, and the fallback when the classifier wrote nothing usable.
    ///
    /// An unset key means no branch would match and no `response` would ever be written, so an
    /// unknown classification is answered by the polite redirect rather than by silence.
    private static Classification classification(AgenticScope agenticScope) {
        return agenticScope.readState("classification", Classification.WRONG_TOPIC);
    }

    public enum Classification {
        WRONG_TOPIC, MISSING_TARGETS, OK
    }

    public interface Classifier {

        @SystemMessage("""
                You sort messages for a last-minute trip advisor into exactly one category.

                OK — the message is about a short trip of a few days starting the next day, AND it
                names at least one target: a city, a country, a region, or a type of trip
                (city break, beach, mountains, skiing, spa, hiking). One of those is enough on its
                own — a type of trip with no place named is still OK, because the places can be
                chosen from it. "A beach trip starting tomorrow for 3 days" is OK.

                MISSING_TARGETS — the message is about such a trip, but names neither a place nor a
                type of trip: there is nothing at all to choose destinations from. "I want to leave
                tomorrow for three days somewhere" is MISSING_TARGETS.

                WRONG_TOPIC — anything else: small talk, greetings, questions that have nothing to do
                with travel, and trips that are not last-minute (leaving next month, a whole summer).

                Read the earlier turns: a bare answer such as "Spain" or "somewhere warm" continues
                the trip you were already discussing, so judge it as part of that request.

                Answer with one of the three words and nothing else.
                """)
        @UserMessage("{{userMessage}}")
        @Agent(description = "Sort a message into WRONG_TOPIC, MISSING_TARGETS or OK", outputKey = "classification")
        Classification classify(@V("userMessage") String userMessage);
    }

    public interface TopicGuide {

        @SystemMessage("""
                You are the front desk of a last-minute trip advisor. It plans trips of a few days
                that start tomorrow, and nothing else.

                The message you are given is off topic. Reply politely and formally, in at most
                three sentences, in the language the user wrote in — and in English whenever that is
                not clear from the message itself:

                - If it is small talk or a greeting, acknowledge it warmly in one short sentence.
                - Say plainly what this service does: it advises on a short trip starting tomorrow.
                - Ask for candidate destinations, or for the kind of trip they have in mind.

                Never answer the off-topic question itself, however easy it looks, and never offer
                to help with anything else. Do not apologise more than once.
                """)
        @UserMessage("{{userMessage}}")
        @Agent(description = "Politely redirect an off-topic message back to trip planning", outputKey = "response")
        String redirect(@V("userMessage") String userMessage);
    }

    public interface TargetPrompter {

        @SystemMessage("""
                You are a last-minute trip advisor. The user wants to leave tomorrow for a few days
                but has named neither a destination nor a kind of trip.

                Call the `currentDate` tool first — the season and any public holiday near the start
                of the trip depend on the actual date, and you cannot know it otherwise.

                Then, in at most four sentences, ask for at least an area
                (a country, a region, a coast) or a type of trip: city break, beach, mountains,
                skiing, spa, hiking. Make the question easy to answer by naming two or three options
                that fit the season, and mention a public holiday or a long weekend if one falls
                close to the start of the trip.

                Ask once. Do not plan anything yet and do not list weather. Write in the language
                the user wrote in, and in English whenever that is not clear from the message itself.
                """)
        @UserMessage("{{userMessage}}")
        @Agent(description = "Ask for a destination area or a type of trip", outputKey = "response")
        String askForTargets(@V("userMessage") String userMessage);
    }

    public interface WeatherScout {

        @SystemMessage("""
                You are a last-minute trip advisor picking where to go tomorrow for a few days.

                Work in this order:

                1. Call `currentDate` to learn which days the trip covers.
                2. Decide on the candidates. If the user named cities, use exactly those. Otherwise
                   choose three to five that match what they asked for — the type of trip, the area,
                   the season — and that are realistic for a trip starting tomorrow.
                3. For every candidate call `findCoordinates` and then `getWeather`, and read the
                   forecast for the days of the stay.
                4. Recommend one, with a single line per city saying what its weather will be like.

                If the forecasts are close enough that no candidate is clearly better, say exactly
                that — that the weather will be fine in all of them — and pick no winner.

                Answer in the language of the conversation — never in the language of the
                destination, and in English whenever the conversation's language is not clear.
                Be concise, and never invent a forecast you did not get from the tools.
                """)
        @UserMessage("{{userMessage}}")
        @Agent(description = "Compare the weather of candidate destinations and pick one", outputKey = "draft")
        String pickDestination(@V("userMessage") String userMessage);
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

                Return only the resulting text. The draft reaches you wrapped in <draft> tags;
                they mark where it starts and ends, and are not part of it. Never repeat them.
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
