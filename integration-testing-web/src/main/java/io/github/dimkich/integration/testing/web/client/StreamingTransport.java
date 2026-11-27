package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Opens streaming connections to the system under test. The contract belongs to the client
 * package, so connection classes do not need to know which HTTP implementation is used. Streaming
 * requires an embedded servlet container; in the {@code MOCK} environment streaming is unavailable.
 */
interface StreamingTransport {

    /**
     * Opens an SSE subscription.
     *
     * @param uri     absolute request URI
     * @param headers prepared request headers, including cookies and customizer headers
     * @return response whose body is the event stream
     */
    CompletableFuture<HttpResponse<InputStream>> openSse(URI uri, HttpHeaders headers);

    /**
     * Opens a WebSocket connection.
     *
     * @param uri      absolute WebSocket URI
     * @param headers  prepared handshake headers
     * @param protocols requested subprotocols, may be empty
     * @param listener frame listener of the connection
     * @return completed when the handshake is done
     */
    CompletableFuture<WebSocket> openWebSocket(URI uri, HttpHeaders headers, List<String> protocols,
                                               WebSocket.Listener listener);

    /**
     * Returns the transport that serves an environment without streaming support. Every operation
     * fails with a diagnostic that names the required web environment.
     *
     * @return unavailable transport
     */
    static StreamingTransport unavailable() {
        return new StreamingTransport() {
            @Override
            public CompletableFuture<HttpResponse<InputStream>> openSse(URI uri, HttpHeaders headers) {
                throw unavailableEnvironment();
            }

            @Override
            public CompletableFuture<WebSocket> openWebSocket(URI uri, HttpHeaders headers, List<String> protocols,
                                                              WebSocket.Listener listener) {
                throw unavailableEnvironment();
            }
        };
    }

    private static IllegalStateException unavailableEnvironment() {
        return new IllegalStateException(StreamingSupport.EMBEDDED_REQUIRED_MESSAGE);
    }
}
