package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.net.URI;
import java.util.function.Consumer;

/**
 * Customizes headers of every request sent by {@link TestHttpClient}, including SSE subscriptions
 * and WebSocket handshakes. The callback receives the resolved request URI and method, so headers
 * may depend on the endpoint, for example when a request must be signed.
 * <p>
 * A test application usually registers one customizer that adds authorization headers from its own
 * token holder. {@link #headers(Consumer)} creates such a customizer from a short callback. When a
 * test declares several clients, the four-argument method can be implemented directly to add
 * headers that depend on the client, for example a token of the client's user.
 */
@FunctionalInterface
public interface TestHttpClientCustomizer {
    /**
     * Adds or replaces headers of the outgoing request.
     *
     * @param client  client that sends the request
     * @param method  HTTP method; {@code GET} for SSE subscriptions and WebSocket handshakes
     * @param uri     resolved absolute request URI
     * @param headers mutable copy of the request headers
     */
    void customize(TestHttpClient client, HttpMethod method, URI uri, HttpHeaders headers);

    /**
     * Creates a customizer for headers that do not depend on the request method or URI.
     *
     * @param customizer modification of mutable request headers
     * @return customizer that applies the given modification to every request
     */
    static TestHttpClientCustomizer headers(Consumer<HttpHeaders> customizer) {
        return (client, method, uri, headers) -> customizer.accept(headers);
    }
}
