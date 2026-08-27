package pl.dykszak.ai.weather;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/// Open-meteo weather tools exposed over MCP.
///
/// `findCoordinates` turns a place name into lat/lon. `getWeather` then fetches
/// current conditions and a daily forecast for those coordinates — the same
/// two open-meteo calls the main-branch `getWeatherAndForecast` tool made as one.
@Slf4j
public class WeatherTools {

    private static final String GEOCODING_URL =
            "https://geocoding-api.open-meteo.com/v1/search?name=%s&count=1&language=en&format=json";
    private static final String WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=%f&longitude=%f"
                    + "&current_weather=true&daily=temperature_2m_max,temperature_2m_min,precipitation_sum"
                    + "&timezone=auto";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final ObjectMapper mapper = new ObjectMapper();

    /// Resolves a place name to the coordinates `getWeather` needs.
    ///
    /// @param location the place the user named
    /// @return JSON with `name`, `country`, `latitude` and `longitude`, or an `error`
    @Tool(name = "findCoordinates", value = "Find the latitude and longitude of a place, as a JSON object. Call this before asking for the weather.")
    public String findCoordinates(
            @P(name = "location", value = "The place to locate (e.g., 'Warsaw', 'London, UK')") String location) {
        log.debug("Looking up coordinates for location: {}", location);
        try {
            String url = GEOCODING_URL.formatted(URLEncoder.encode(location, StandardCharsets.UTF_8));
            String body = get(url);
            if (body == null) {
                return error("Failed to contact the geocoding service");
            }

            Map<String, Object> parsed = mapper.readValue(body, Map.class);
            List<Map<String, Object>> results = (List<Map<String, Object>>) parsed.get("results");
            if (results == null || results.isEmpty()) {
                return error("Location not found");
            }

            Map<String, Object> first = results.getFirst();
            Map<String, Object> place = new LinkedHashMap<>();
            place.put("name", first.get("name"));
            place.put("country", first.get("country"));
            place.put("latitude", first.get("latitude"));
            place.put("longitude", first.get("longitude"));
            return mapper.writeValueAsString(place);

        } catch (Exception e) {
            log.error("Error looking up coordinates for location: {}", location, e);
            return error("Unexpected error occurred");
        }
    }

    /// Current weather and daily forecast for coordinates from open-meteo.
    ///
    /// @param latitude  from `findCoordinates`
    /// @param longitude from `findCoordinates`
    /// @return open-meteo forecast JSON, or an `error`
    @Tool(name = "getWeather", value = "Get current weather and a daily forecast for coordinates, as a JSON object. Call findCoordinates first.")
    public String getWeather(
            @P(name = "latitude", value = "Latitude of the location") double latitude,
            @P(name = "longitude", value = "Longitude of the location") double longitude) {
        log.debug("Checking weather for latitude={}, longitude={}", latitude, longitude);
        try {
            String url = String.format(Locale.US, WEATHER_URL, latitude, longitude);
            String body = get(url);
            if (body == null) {
                return error("Failed to contact weather service");
            }

            Map<String, Object> weather = mapper.readValue(body, Map.class);
            if (weather == null || !weather.containsKey("current_weather")) {
                return error("Weather data not found");
            }
            return mapper.writeValueAsString(weather);

        } catch (Exception e) {
            log.error("Error checking weather for latitude={}, longitude={}", latitude, longitude, e);
            return error("Unexpected error occurred");
        }
    }

    private String get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        try (java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .followRedirects(java.net.http.HttpClient.Redirect.ALWAYS)
                .connectTimeout(REQUEST_TIMEOUT)
                .build()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body() == null) {
                return null;
            }
            return response.body();
        }
    }

    private String error(String message) {
        return "{\"error\": \"" + message + "\"}";
    }
}
