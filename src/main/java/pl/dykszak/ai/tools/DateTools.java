package pl.dykszak.ai.tools;

import dev.langchain4j.agent.tool.Tool;
import pl.dykszak.ai.io.Chat;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

/// The one thing the model cannot know on its own: what day it is.
///
/// A last-minute planner reasons about the season and about the public holidays around the
/// start of the trip, and both follow from today's date. This is a local tool — unlike the
/// weather tools it needs no server and no key, so it stays here rather than in `weather-mcp`.
public class DateTools {

    /// Today and the day a last-minute trip would start, as one sentence.
    ///
    /// @return today's date and tomorrow's, each with its day of the week
    @Tool("Today's date and the date a trip starting the next day would begin. Call this before "
            + "reasoning about the season, about holidays, or about any date.")
    public String currentDate() {
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);
        String answer = "Today is %s, %s. A trip starting the next day starts on %s, %s."
                .formatted(dayOfWeek(today), today, dayOfWeek(tomorrow), tomorrow);
        Chat.printShortened("date", "currentDate", answer);
        return answer;
    }

    private static String dayOfWeek(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }
}
