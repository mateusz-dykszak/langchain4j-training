package pl.dykszak.ai.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import pl.dykszak.ai.utils.Http;
import pl.dykszak.ai.utils.HttpClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Tool for checking weather for a given location.
 */
@Slf4j
public class WeatherTools {

    private final Http http;

    public WeatherTools() {
        this(new Http(new HttpClient()));
    }

    public WeatherTools(Http http) {
        this.http = http;
    }

    /**
     * Checks the weather for a given location.
     *
     * @param location The location to check the weather for (e.g., 'Warsaw', 'London, UK')
     * @return A description of the weather in the given location
     */
    @Tool(name = "getWeatherAndForecast", value = "Check the weather and forecast for a given location and return it as a JSON object.")
    public String getWeatherAndForecast(@P("The location to check the weather and forecast for (e.g., 'Warsaw', 'London, UK')") String location) {
        log.debug("Checking weather and forecast for location: {}", location);
        try {
            // 1. Geocoding: Get coordinates for the location
            String geocodingUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(location, StandardCharsets.UTF_8) + "&count=1&language=en&format=json";
            Http.Response<String> geocodingResponseWrapper = http.get(geocodingUrl);
            if (geocodingResponseWrapper == null || geocodingResponseWrapper.body() == null) {
                return "{\"error\": \"Failed to contact geocoding service\"}";
            }
            String geocodingJsonResponse = geocodingResponseWrapper.body();
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            Map<String, Object> geocodingResponse = mapper.readValue(geocodingJsonResponse, Map.class);
            
            if (geocodingResponse == null || !geocodingResponse.containsKey("results")) {
                return "{\"error\": \"Location not found\"}";
            }
            
            List<Map<String, Object>> results = (List<Map<String, Object>>) geocodingResponse.get("results");
            if (results == null || results.isEmpty()) {
                return "{\"error\": \"Location not found\"}";
            }
            
            Map<String, Object> firstResult = results.get(0);
            double lat = ((Number) firstResult.get("latitude")).doubleValue();
            double lon = ((Number) firstResult.get("longitude")).doubleValue();
            String name = (String) firstResult.get("name");
            String country = (String) firstResult.get("country");

            // 2. Weather: Get current weather and forecast for the coordinates
            String weatherUrl = String.format("https://api.open-meteo.com/v1/forecast?latitude=%f&longitude=%f&current_weather=true&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&timezone=auto", lat, lon);
            Http.Response<String> weatherResponseWrapper = http.get(weatherUrl);
            if (weatherResponseWrapper == null || weatherResponseWrapper.body() == null || weatherResponseWrapper.code() != 200) {
                return "{\"error\": \"Failed to contact weather service\"}";
            }
            String weatherJsonResponse = weatherResponseWrapper.body();
            Map<String, Object> weatherResponse = mapper.readValue(weatherJsonResponse, Map.class);
            
            if (weatherResponse == null || !weatherResponse.containsKey("current_weather")) {
                return "{\"error\": \"Weather data not found\"}";
            }
            
            weatherResponse.put("location", Map.of("name", name, "country", country));
            
            return mapper.writeValueAsString(weatherResponse);
            
        } catch (Exception e) {
            log.error("Error checking weather and forecast for location: {}", location, e);
            return "{\"error\": \"Unexpected error occurred\"}";
        }
    }

    private String getWeatherDescription(int code) {
        return switch (code) {
            case 0 -> "clear sky";
            case 1, 2, 3 -> "mainly clear, partly cloudy, or overcast";
            case 45, 48 -> "fog and depositing rime fog";
            case 51, 53, 55 -> "drizzle: light, moderate, or dense intensity";
            case 56, 57 -> "freezing drizzle: light or dense intensity";
            case 61, 63, 65 -> "rain: slight, moderate, or heavy intensity";
            case 66, 67 -> "freezing rain: light or heavy intensity";
            case 71, 73, 75 -> "snow fall: slight, moderate, or heavy intensity";
            case 77 -> "snow grains";
            case 80, 81, 82 -> "rain showers: slight, moderate, or violent";
            case 85, 86 -> "snow showers slight or heavy";
            case 95 -> "thunderstorm: slight or moderate";
            case 96, 99 -> "thunderstorm with slight or heavy hail";
            default -> "nice";
        };
    }
}
