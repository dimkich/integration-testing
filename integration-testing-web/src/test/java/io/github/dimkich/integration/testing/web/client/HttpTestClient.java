package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.web.dto.HttpTestResult;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import lombok.RequiredArgsConstructor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * Small HTTP client used as the system under test in web module tests.
 */
@RequiredArgsConstructor
public class HttpTestClient {
    private final WebServerManager manager;
    private final ObjectMapper objectMapper;
    private final HttpClient client = InsecureHttpClientFactory.builder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private volatile CompletableFuture<HttpTestResult> asyncResult;

    public HttpTestResult get(String path) {
        return request("default", path, "GET", null, null, null);
    }

    /**
     * Sends a GET request with an extra header.
     *
     * @param path  request path
     * @param name  header name
     * @param value header value
     * @return response status and body
     */
    public HttpTestResult getWithHeader(String path, String name, String value) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(manager.getUrl("default") + path))
                .timeout(Duration.ofSeconds(10))
                .header(name, value)
                .GET()
                .build();
        return execute(request);
    }

    public HttpTestResult post(String path, Object body) {
        return request("default", path, "POST", body, "application/json", null);
    }

    /**
     * Sends a POST request with a body larger than the diagnostic limit of the mock server.
     *
     * @param path request path
     * @return response status and body
     */
    public HttpTestResult postLarge(String path) {
        return request("default", path, "POST", "a".repeat(5000), "text/plain", null);
    }

    public void getAsync(String path) {
        asyncResult = CompletableFuture.supplyAsync(() -> get(path));
    }

    public HttpTestResult awaitAsync() {
        if (asyncResult == null) {
            throw new IllegalStateException("No asynchronous request has been started");
        }
        return asyncResult.join();
    }

    /**
     * Sends a request described by all of its parts. XML tests use this method instead of
     * method-specific wrappers; the literal {@code none} means an absent value.
     */
    public HttpTestResult request(String server, String path, String method, Object body, String contentType,
                                  String authorization) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(manager.getUrl(server) + path))
                .timeout(Duration.ofSeconds(10));
        if (present(contentType)) {
            builder.header("Content-Type", contentType);
        }
        if (present(authorization)) {
            builder.header("Authorization", authorization);
        }
        String payload = requestBody(body);
        HttpRequest.BodyPublisher publisher = payload == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(payload);
        builder.method(method, publisher);
        return execute(builder.build());
    }

    /**
     * Sends a raw HTTP/1.1 request with {@code Connection: close}. The JDK client forbids
     * overriding this header, so a plain socket is used.
     *
     * @param path request path with an optional query string
     * @return response status and body
     */
    public HttpTestResult getClose(String path) {
        URI uri = URI.create(manager.getUrl("default") + path);
        String target = uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        String request = "GET " + target + " HTTP/1.1\r\n"
                + "Host: " + uri.getHost() + ":" + uri.getPort() + "\r\n"
                + "Connection: close\r\n\r\n";
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(request.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                    java.nio.charset.StandardCharsets.UTF_8));
            String statusLine = reader.readLine();
            if (statusLine == null) {
                throw new IllegalStateException("HTTP response is empty");
            }
            int status = Integer.parseInt(statusLine.split(" ")[1]);
            int contentLength = 0;
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                if (line.regionMatches(true, 0, "Content-Length:", 0, 15)) {
                    contentLength = Integer.parseInt(line.substring(15).trim());
                }
            }
            char[] body = new char[contentLength];
            int offset = 0;
            while (offset < contentLength) {
                int read = reader.read(body, offset, contentLength - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            return new HttpTestResult(status, offset == 0 ? null : new String(body, 0, offset));
        } catch (IOException e) {
            return new HttpTestResult(-1, e.getClass().getSimpleName());
        }
    }

    private HttpTestResult execute(HttpRequest request) {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            String responseBody = response.body();
            return new HttpTestResult(response.statusCode(),
                    responseBody == null || responseBody.isEmpty() ? null : responseBody);
        } catch (IOException e) {
            return new HttpTestResult(-1, e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("HTTP request interrupted", e);
        }
    }

    private static boolean present(String value) {
        return value != null && !"none".equals(value);
    }

    private String requestBody(Object body) {
        if (body == null || "none".equals(body)) {
            return null;
        }
        return body instanceof String text ? text : json(body);
    }

    private String json(Object body) {
        if (body == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize request body", e);
        }
    }
}
