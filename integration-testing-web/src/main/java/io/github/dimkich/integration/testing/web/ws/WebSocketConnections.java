package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.client.StreamingSupport;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectionRegistry;
import io.github.dimkich.integration.testing.web.stream.StreamingConnection;
import org.springframework.http.RequestEntity;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * WebSocket connections of the test client. Owns the connections, sends outbound frames, publishes
 * received frames as {@link WebSocketMessage} messages and clears the WebSocket delivery state
 * together with the connections.
 * <p>
 * Connections are declared by {@code WebSocketConnect} initialization elements and are bound to one
 * client declared by {@link io.github.dimkich.integration.testing.web.EnableTestWeb}. When several
 * clients are declared, the connection element specifies the client by name.
 */
public class WebSocketConnections extends AbstractConnectionRegistry<WebSocketConnection> {
    private final Duration defaultConnectTimeout;
    private final Duration firstFrameTimeout;
    private final WsDelivery delivery;

    /**
     * Creates the WebSocket connection registry.
     *
     * @param clients           clients declared by the test
     * @param testMessages      captured message queue
     * @param connectTimeout    default connection and handshake timeout
     * @param firstFrameTimeout maximum wait for WebSocket readiness after the handshake
     * @param delivery          delivery state shared with instrumentation hooks
     */
    public WebSocketConnections(TestHttpClients clients, TestMessages testMessages,
                                Duration connectTimeout, Duration firstFrameTimeout, WsDelivery delivery) {
        super(clients, testMessages, "WebSocket", WebSocketConnection.class);
        this.defaultConnectTimeout = connectTimeout;
        this.firstFrameTimeout = firstFrameTimeout;
        this.delivery = delivery;
    }

    /**
     * Opens or replaces a WebSocket connection.
     *
     * @param init     connection declaration
     * @param dataType type of the frame payload, may be {@code null}
     */
    public void webSocket(WebSocketConnect init, Type dataType) {
        open(init, dataType);
    }

    /**
     * Sends a frame through an active WebSocket connection.
     *
     * @param message frame to send
     */
    @SuppressWarnings("resource")
    public void sendWebSocket(WebSocketMessage message) {
        String connection = StreamingSupport.connectionName(message.getConnection());
        WebSocketConnection webSocket = find(connection);
        if (webSocket == null) {
            throw new IllegalStateException("No active WebSocket connection [" + connection + "]");
        }
        webSocket.send(message);
        webSocket.recordClientFrame();
    }

    /**
     * Checks whether a WebSocket connection with the given name is open.
     *
     * @param connection connection name
     * @return {@code true} when the connection is registered and still open
     */
    @SuppressWarnings("resource")
    public boolean hasWebSocket(String connection) {
        WebSocketConnection webSocket = find(connection);
        return webSocket != null && webSocket.isOpen();
    }

    /**
     * Checks whether a WebSocket connection with the given name is registered, even if the server
     * has already closed it. Used by the inbound sender to report a connection-specific error
     * instead of falling back to another sender.
     *
     * @param connection connection name
     * @return {@code true} when a connection with the given name was opened
     */
    @SuppressWarnings("resource")
    public boolean hasRegisteredWebSocket(String connection) {
        return find(connection) != null;
    }

    /**
     * Waits until every connection has received the response it is waiting for.
     *
     * @param timeout maximum wait
     */
    public void awaitResponses(Duration timeout) {
        connectionValues().forEach(connection -> connection.awaitResponse(timeout));
    }

    /**
     * Waits until the application has handled every frame sent by the client.
     *
     * @param timeout maximum wait
     */
    public void awaitHandled(Duration timeout) {
        delivery.awaitWsHandled(timeout.toMillis());
    }

    /**
     * Closes all WebSocket connections and clears their delivery state.
     */
    public void clearWebSockets() {
        clear();
    }

    @Override
    protected StreamingConnection openConnection(TestHttpClient client, Consumer<AbstractMessage> sink,
                                                 String connection, RequestEntity<?> request, Type dataType,
                                                 Duration connectTimeout) {
        WebSocketConnection next = new WebSocketConnection(client, sink, connection, request, dataType,
                connectTimeout == null ? defaultConnectTimeout : connectTimeout, firstFrameTimeout, delivery);
        next.open();
        return next;
    }

    @Override
    protected boolean requiresSameClient(StreamingConnection previous) {
        return connection(previous).isOpen();
    }

    @Override
    protected void clearDeliveryState() {
        delivery.clearWs();
    }
}
