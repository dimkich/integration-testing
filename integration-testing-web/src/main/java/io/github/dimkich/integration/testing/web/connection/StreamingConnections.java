package io.github.dimkich.integration.testing.web.connection;

import io.github.dimkich.integration.testing.web.delivery.SseDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.sse.SseConnect;
import io.github.dimkich.integration.testing.web.sse.SseConnections;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnect;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnections;
import io.github.dimkich.integration.testing.web.ws.WebSocketMessage;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;

import java.lang.reflect.Type;
import java.time.Duration;

/**
 * Streaming connections to the system under test. Coordinates the SSE and WebSocket registries and
 * participates in wait-completion: it waits until the client has received every tracked event or
 * frame written by the system under test and, when the {@code await-handled-frames} option is
 * enabled, until the application has handled the frames sent by the client.
 * <p>
 * The registry keeps the public connection operations that test probes use directly. Opening and
 * clearing connections is delegated to {@link SseConnections} and {@link WebSocketConnections}.
 */
public class StreamingConnections implements AutoCloseable {
    private final SseConnections sse;
    private final WebSocketConnections webSockets;
    private final SseDelivery sseDelivery;
    private final WsDelivery wsDelivery;
    private final Duration deliveryTimeout;
    private final boolean awaitHandledFrames;

    /**
     * Creates the streaming connection coordinator.
     *
     * @param sse                SSE connection registry
     * @param webSockets         WebSocket connection registry
     * @param sseDelivery        delivery state of SSE subscriptions
     * @param wsDelivery         delivery state of WebSocket connections
     * @param deliveryTimeout    timeout for waiting for events and frames written by the system under test
     * @param awaitHandledFrames whether to wait for the application to handle inbound frames
     */
    public StreamingConnections(SseConnections sse, WebSocketConnections webSockets, SseDelivery sseDelivery,
                                WsDelivery wsDelivery, Duration deliveryTimeout, boolean awaitHandledFrames) {
        this.sse = sse;
        this.webSockets = webSockets;
        this.sseDelivery = sseDelivery;
        this.wsDelivery = wsDelivery;
        this.deliveryTimeout = deliveryTimeout;
        this.awaitHandledFrames = awaitHandledFrames;
    }

    /**
     * Opens or replaces an SSE subscription.
     *
     * @param init     connection declaration
     * @param dataType type of the event data, may be {@code null}
     */
    public void sse(SseConnect init, Type dataType) {
        sse.sse(init, dataType);
    }

    /**
     * Opens or replaces a WebSocket connection.
     *
     * @param init     connection declaration
     * @param dataType type of the frame payload, may be {@code null}
     */
    public void webSocket(WebSocketConnect init, Type dataType) {
        webSockets.webSocket(init, dataType);
    }

    /**
     * Sends a frame through an active WebSocket connection.
     *
     * @param message frame to send
     */
    public void sendWebSocket(WebSocketMessage message) {
        webSockets.sendWebSocket(message);
    }

    /**
     * Checks whether an SSE connection with the given name is open.
     *
     * @param connection connection name
     * @return {@code true} when the connection is registered and still open
     */
    public boolean hasSse(String connection) {
        return sse.isOpen(connection);
    }

    /**
     * Checks whether a WebSocket connection with the given name is open.
     *
     * @param connection connection name
     * @return {@code true} when the connection is registered and still open
     */
    public boolean hasWebSocket(String connection) {
        return webSockets.hasWebSocket(connection);
    }

    /**
     * @return {@code true} when no SSE or WebSocket connection is registered
     */
    public boolean hasNoConnections() {
        return sse.isEmpty() && webSockets.isEmpty();
    }

    /**
     * @return number of messages captured from all connections
     */
    public long getReceivedCount() {
        return sse.getReceivedCount() + webSockets.getReceivedCount();
    }

    /**
     * Waits until the client has received every tracked event or frame written by the system under
     * test and, when the {@code await-handled-frames} option is enabled, until the application has
     * handled the frames sent by the client.
     */
    public void awaitSent() {
        if (hasNoConnections()) {
            return;
        }
        webSockets.awaitResponses(deliveryTimeout);
        if (awaitHandledFrames) {
            webSockets.awaitHandled(deliveryTimeout);
        }
        sseDelivery.awaitSse(deliveryTimeout.toMillis());
        wsDelivery.awaitWs(deliveryTimeout.toMillis());
    }

    /**
     * Waits until the application has handled every WebSocket frame sent by the client, using the
     * configured delivery timeout.
     */
    public void awaitWsHandled() {
        webSockets.awaitHandled(deliveryTimeout);
    }

    /**
     * Closes all connections and clears delivery state.
     */
    public void clear() {
        clearSse();
        clearWebSockets();
    }

    /**
     * Closes all SSE connections and clears their delivery state.
     */
    public void clearSse() {
        sse.clearSse();
    }

    /**
     * Closes all WebSocket connections and clears their delivery state.
     */
    public void clearWebSockets() {
        webSockets.clearWebSockets();
    }

    /**
     * Closes client connections when the Spring context is closing and before lifecycle beans stop
     * the embedded servers. The servers then stop without open test streams, and the client
     * listeners do not report a normal shutdown as a connection failure.
     */
    @EventListener(ContextClosedEvent.class)
    void onContextClosed() {
        clear();
    }

    @Override
    public void close() {
        clear();
    }
}
