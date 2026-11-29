package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.RequestEntity;

import java.net.URI;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Handshake of one test WebSocket connection.
 * <p>
 * The request is described by an ordinary {@link RequestEntity}: URL, headers and protocol
 * negotiation are taken from it. The test session key is added to the prepared headers, so the
 * application can bind delivery state to this connection.
 */
final class WebSocketHandshake {
    private static final String PROTOCOLS_HEADER = "Sec-WebSocket-Protocol";

    private final TestHttpClient client;
    private final RequestEntity<?> request;
    private final String url;
    private final Duration connectTimeout;

    WebSocketHandshake(TestHttpClient client, RequestEntity<?> request, String url, Duration connectTimeout) {
        this.client = client;
        this.request = request;
        this.url = url;
        this.connectTimeout = connectTimeout;
    }

    /**
     * Resolves the request URL and prepares the handshake headers.
     *
     * @return prepared handshake
     */
    Prepared prepare() {
        // The resolver interface keeps the checked exception visible: a test can stub the client
        // to report an interrupted resolution through the instrumentation hook.
        TargetResolver resolver = () -> client.resolve(request.getUrl());
        URI target;
        try {
            target = resolver.resolve();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WebSocket handshake with " + url + " was interrupted", e);
        }
        HttpHeaders headers = client.prepareHeaders(request.getHeaders(), HttpMethod.GET, target);
        List<String> protocols = BootHttpHeaders.values(headers, PROTOCOLS_HEADER);
        return new Prepared(target, headers, protocols);
    }

    /**
     * Opens the WebSocket connection and waits for the handshake response.
     *
     * @param prepared prepared request and headers
     * @param key      session key sent in the handshake
     * @param listener frame listener of the connection
     * @return open connection
     */
    WebSocket open(Prepared prepared, WsSessionKey key, WebSocket.Listener listener) {
        prepared.headers().set(WebDelivery.WS_SESSION_HEADER, key.value());
        try {
            return client.openWebSocket(WebSocketUrls.fromHttpUri(prepared.target()), prepared.headers(),
                            prepared.protocols(), listener)
                    .get(connectTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            String details = cause instanceof WebSocketHandshakeException handshake
                    ? ", status " + handshake.getResponse().statusCode() : "";
            throw new IllegalStateException("WebSocket handshake with " + url + " failed" + details, cause);
        } catch (TimeoutException e) {
            throw new IllegalStateException("WebSocket handshake with " + url + " timed out after "
                    + connectTimeout, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WebSocket handshake with " + url + " was interrupted", e);
        }
    }

    @FunctionalInterface
    private interface TargetResolver {

        /**
         * A test may stub the client to report an interrupted resolution through the
         * instrumentation hook, although the client method does not declare the exception.
         */
        @SuppressWarnings("RedundantThrows")
        URI resolve() throws InterruptedException;
    }

    /**
     * Resolved request and prepared headers of a handshake.
     *
     * @param target    resolved HTTP URI of the endpoint
     * @param headers   prepared handshake headers
     * @param protocols requested subprotocols
     */
    record Prepared(URI target, HttpHeaders headers, List<String> protocols) {

        /**
         * @return endpoint path used in delivery diagnostics
         */
        String path() {
            return target.getPath();
        }
    }
}
