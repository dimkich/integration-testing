package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Real HTTP transport based on {@code java.net.http.HttpClient}. The same client is used for
 * ordinary requests, SSE subscriptions and WebSocket handshakes, so cookies and TLS settings are
 * shared by all transports of one test client.
 */
final class JdkHttpTransport implements HttpTransport {
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    JdkHttpTransport(HttpClient httpClient, Duration requestTimeout) {
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public RawHttpResponse send(URI uri, HttpMethod method, HttpHeaders headers, byte[] body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri);
        if (requestTimeout != null) {
            builder.timeout(requestTimeout);
        }
        builder.method(method.name(), body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(body));
        JdkHttpHeaders.apply(builder, headers);
        try {
            HttpResponse<byte[]> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return new RawHttpResponse(HttpStatusCode.valueOf(response.statusCode()),
                    reasonPhrase(response.statusCode()), JdkHttpHeaders.toSpringHeaders(response),
                    response.body());
        } catch (IOException e) {
            throw new IllegalStateException("HTTP request to " + uri + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("HTTP request to " + uri + " was interrupted", e);
        }
    }

    private static String reasonPhrase(int status) {
        HttpStatus resolved = HttpStatus.resolve(status);
        return resolved == null ? "" : resolved.getReasonPhrase();
    }
}
