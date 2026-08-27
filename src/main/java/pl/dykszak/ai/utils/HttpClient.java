package pl.dykszak.ai.utils;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static java.lang.Thread.currentThread;

/**
 * Utility class for sending HTTP requests.
 * Uses the Java HttpClient to send HTTP requests and provides verbose logging capabilities.
 */
@Slf4j
public class HttpClient {

    private static boolean verbose = true;

    /**
     * Enables verbose mode for printing request and response details.
     * When enabled, HTTP requests and responses will be printed to standard output.
     */
    public static void verbose() {
        verbose = true;
    }

    /**
     * Disables verbose mode for printing request and response details.
     * When disabled, HTTP requests and responses will not be printed to standard output.
     */
    public static void quiet() {
        verbose = false;
    }

    /**
     * Sends an HTTP request and returns the response body as a String.
     *
     * @param httpRequest The HTTP request to send
     * @return The response body as a String, or null if the request was interrupted
     */
    public HttpResponse<String> sendHttpRequest(HttpRequest httpRequest) {
        try (java.net.http.HttpClient httpClient = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.ALWAYS).build()) {
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (InterruptedException e) {
            currentThread().interrupt();
            return null;
        }
    }

    /**
     * Sends an HTTP request and returns the response body as a byte array.
     * This is useful for downloading binary files.
     *
     * @param httpRequest The HTTP request to send
     * @return The response body as a byte array, or null if the request was interrupted
     */
    public HttpResponse<byte[]> sendHttpRequestForBytes(HttpRequest httpRequest) {
        try (java.net.http.HttpClient httpClient = java.net.http.HttpClient.newHttpClient()) {
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (InterruptedException e) {
            currentThread().interrupt();
            return null;
        }
    }
}
