package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Streaming transport based on {@code java.net.http.HttpClient}. The same client is used for
 * ordinary requests, SSE subscriptions and WebSocket handshakes, so cookies and TLS settings are
 * shared by all transports of one test client.
 */
final class JdkStreamingTransport implements StreamingTransport {
    private final HttpClient httpClient;

    JdkStreamingTransport(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public CompletableFuture<HttpResponse<InputStream>> openSse(URI uri, HttpHeaders headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).GET();
        JdkHttpHeaders.apply(builder, headers);
        return httpClient.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    @Override
    public CompletableFuture<WebSocket> openWebSocket(URI uri, HttpHeaders headers, List<String> protocols,
                                                      WebSocket.Listener listener) {
        WebSocket.Builder builder = httpClient.newWebSocketBuilder();
        if (!protocols.isEmpty()) {
            builder.subprotocols(protocols.get(0), protocols.subList(1, protocols.size()).toArray(String[]::new));
        }
        JdkHttpHeaders.applyWebSocket(builder, headers);
        return builder.buildAsync(uri, listener);
    }
}
