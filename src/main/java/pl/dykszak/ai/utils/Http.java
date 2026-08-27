package pl.dykszak.ai.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

/**
 * Simple wrapper around {@link HttpClient} for basic GET and POST requests.
 */
@Slf4j
public class Http {

    public record Response<T>(int code, T body, String contentType, Map<String, List<String>> headers) {
    }

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    public Http(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * Performs an HTTP GET request to the specified URL.
     *
     * @param url          The URL to send the GET request to
     * @param acceptHeader The value for the Accept header, may be null
     * @return The response, or null if the request was interrupted
     */
    public Response<String> get(String url, String acceptHeader) {
        return response(httpClient.sendHttpRequest(request(url, acceptHeader, null, null)));
    }

    /**
     * Performs an HTTP GET request to the specified URL.
     *
     * @param url The URL to send the GET request to
     * @return The response, or null if the request was interrupted
     */
    public Response<String> get(String url) {
        return get(url, null);
    }

    /**
     * Performs an HTTP GET request and returns the response body as a byte array,
     * which is useful for downloading binary files.
     *
     * @param url The URL to send the GET request to
     * @return The response, or null if the request was interrupted
     */
    public Response<byte[]> getBytes(String url) {
        return response(httpClient.sendHttpRequestForBytes(request(url, null, null, null)));
    }

    /**
     * Performs an HTTP POST request with the given body and content type.
     *
     * @param url          The URL to send the POST request to
     * @param body         The request body
     * @param contentType  The value for the Content-Type header
     * @param acceptHeader The value for the Accept header, may be null
     * @return The response, or null if the request was interrupted
     */
    public Response<String> post(String url, String body, String contentType, String acceptHeader) {
        return response(httpClient.sendHttpRequest(request(url, acceptHeader, body, contentType)));
    }

    /**
     * Performs an HTTP POST request with the given body and content type.
     *
     * @param url         The URL to send the POST request to
     * @param body        The request body
     * @param contentType The value for the Content-Type header
     * @return The response, or null if the request was interrupted
     */
    public Response<String> post(String url, String body, String contentType) {
        return post(url, body, contentType, null);
    }

    /**
     * Performs an HTTP POST request with JSON content type.
     *
     * @param url    The URL to send the POST request to
     * @param object The object to be serialized to JSON and sent in the request body
     * @return The response, or null if the request was interrupted
     * @throws RuntimeException If the object cannot be serialized to JSON
     */
    public Response<String> postJson(String url, Object object) {
        return post(url, json(object), "application/json");
    }

    /**
     * Performs an HTTP POST request with JSON content type and deserializes the response.
     *
     * @param <R>          The type to which the response should be deserialized
     * @param url          The URL to send the POST request to
     * @param object       The object to be serialized to JSON and sent in the request body
     * @param responseType The class representing the type to deserialize the response to
     * @return The deserialized response object, or null if there was no response body
     * @throws RuntimeException If the JSON cannot be processed
     */
    public <R> R postJson(String url, Object object, Class<R> responseType) {
        Response<String> response = postJson(url, object);
        if (response == null || response.body() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(response.body(), responseType);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Performs an HTTP POST request with form URL-encoded content type.
     *
     * @param url  The URL to send the POST request to
     * @param body The form data to be sent in the request body
     * @return The response, or null if the request was interrupted
     */
    public Response<String> postForm(String url, String body) {
        return post(url, body, "application/x-www-form-urlencoded");
    }

    private String json(Object object) {
        if (object instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private static HttpRequest request(String url, String acceptHeader, String body, String contentType) {
        HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url));

        if (body != null) {
            builder.POST(HttpRequest.BodyPublishers.ofString(body))
                    .header("Content-Type", contentType);
        } else {
            builder.GET();
        }

        if (acceptHeader != null && !acceptHeader.isBlank()) {
            builder.header("Accept", acceptHeader);
        }

        HttpRequest request = builder.build();
        log.debug("HTTP Request: {} {}", request, body != null ? body : "without body");
        return request;
    }

    private static <R> Response<R> response(HttpResponse<R> httpResponse) {
        if (httpResponse == null) {
            return null;
        }
        log.debug("HTTP Response: {}", httpResponse);
        return new Response<>(
                httpResponse.statusCode(),
                httpResponse.body(),
                httpResponse.headers().firstValue("Content-Type").orElse(null),
                httpResponse.headers().map()
        );
    }
}
