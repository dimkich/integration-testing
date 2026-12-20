package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.client.StreamingSupport;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.RequestEntity;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Common registry of streaming connections declared by {@code SseConnect} and
 * {@code WebSocketConnect} init elements.
 * <p>
 * The registry owns the connection lifecycle: resolving the client, replacing a connection with
 * the same name, publishing received messages and clearing the delivery state together with the
 * connections. Concrete transports only open a new connection and provide their delivery state.
 * <p>
 * Connections are bound to one client declared by
 * {@link io.github.dimkich.integration.testing.web.EnableTestWeb}. When several clients are
 * declared, the connection element specifies the client by name.
 *
 * @param <C> type of the transport connection
 */
@Slf4j
public abstract class AbstractConnectionRegistry<C extends StreamingConnection> implements AutoCloseable {
    private final TestHttpClients clients;
    private final TestMessages testMessages;
    private final String transportName;
    private final Class<C> connectionType;
    private final Map<String, C> connections = new ConcurrentHashMap<>();
    private final AtomicLong received = new AtomicLong();

    /**
     * Creates the registry.
     *
     * @param clients        clients declared by the test
     * @param testMessages   captured message queue
     * @param transportName  transport name used in diagnostics
     * @param connectionType concrete connection type opened by the transport
     */
    protected AbstractConnectionRegistry(TestHttpClients clients, TestMessages testMessages, String transportName,
                                         Class<C> connectionType) {
        this.clients = clients;
        this.testMessages = testMessages;
        this.transportName = transportName;
        this.connectionType = connectionType;
    }

    /**
     * Opens or replaces a connection declared by an init element.
     *
     * @param init     connection declaration, must contain a request
     * @param dataType type of the captured payload, may be {@code null}
     * @throws IllegalArgumentException when the declaration has no request
     */
    protected final void open(AbstractConnectInit init, Type dataType) {
        if (init.getRequest() == null) {
            throw new IllegalArgumentException("Connection declaration requires a request");
        }
        StreamingSupport.requireEnabled(clients);
        StreamingSupport.requireEmbedded(clients);
        TestHttpClient client = clients.resolve(init.getClient());
        String connection = StreamingSupport.connectionName(init.getConnection());
        C previous = connections.get(connection);
        if (previous != null) {
            replace(connection, previous, client);
        }
        C next = connectionType.cast(openConnection(client, this::publish, connection, init.getRequest(),
                dataType, init.getConnectTimeout()));
        connections.put(connection, next);
    }

    /**
     * Closes one connection by its name and removes it from the registry. When no connections
     * remain, the delivery state of the transport is cleared.
     *
     * @param connection connection name, the default name is applied when empty
     */
    public final void close(String connection) {
        C previous = connections.remove(StreamingSupport.connectionName(connection));
        if (previous != null) {
            previous.close();
            afterClose(previous);
        }
        if (connections.isEmpty()) {
            clearDeliveryState();
        }
    }

    /**
     * Checks whether the named connection is registered and still open.
     *
     * @param connection connection name, the default name is applied when empty
     * @return {@code true} when the connection is open
     */
    @SuppressWarnings("resource")
    public final boolean isOpen(String connection) {
        C current = find(connection);
        return current != null && current.isOpen();
    }

    /**
     * Closes the previous connection before a new connection with the same name is opened.
     * <p>
     * A connection of another client is rejected while it is open. A closed WebSocket connection
     * does not block the replacement, because the server may have closed it between test parts.
     *
     * @param connection connection name
     * @param previous   registered connection
     * @param client     client of the new connection
     */
    protected void replace(String connection, StreamingConnection previous, TestHttpClient client) {
        if (requiresSameClient(previous)) {
            StreamingSupport.requireSameClient(connection, previous.getClientName(), client.getName(),
                    transportName);
        }
        connections.remove(connection, connectionType.cast(previous));
        previous.close();
        afterClose(previous);
    }

    /**
     * Hook invoked after a connection has been closed by the registry.
     *
     * @param connection closed connection
     */
    protected void afterClose(StreamingConnection connection) {
    }

    /**
     * Checks whether replacing the connection must be bound to the same client.
     *
     * @param previous registered connection
     * @return {@code true} when the clients must match even for a closed connection
     */
    protected boolean requiresSameClient(StreamingConnection previous) {
        return true;
    }

    /**
     * Opens a new connection. The returned connection is already open.
     *
     * @param client           client of the connection
     * @param sink             consumer of captured messages
     * @param connection       connection name
     * @param request          connection request
     * @param dataType         type of the captured payload, may be {@code null}
     * @param connectTimeout   per-connection timeout, {@code null} means the registry default
     * @return opened connection
     */
    protected abstract StreamingConnection openConnection(TestHttpClient client, Consumer<AbstractMessage> sink,
                                                          String connection, RequestEntity<?> request, Type dataType,
                                                          Duration connectTimeout);

    /**
     * Clears the delivery state of the transport.
     */
    protected abstract void clearDeliveryState();

    /**
     * Closes all connections and clears the delivery state.
     */
    protected final void clear() {
        closeConnections();
        clearDeliveryState();
    }

    /**
     * Casts a registered connection to the concrete type of this registry.
     *
     * @param connection registered connection
     * @return typed connection
     */
    protected final C connection(StreamingConnection connection) {
        return connectionType.cast(connection);
    }

    /**
     * Returns a registered connection by name.
     *
     * @param connection connection name, the default name is applied when empty
     * @return connection or {@code null}
     */
    protected final C find(String connection) {
        return connections.get(StreamingSupport.connectionName(connection));
    }

    /**
     * Returns the registered connections. The collection is a live view owned by the registry.
     *
     * @return registered connections
     */
    protected final Collection<C> connectionValues() {
        return connections.values();
    }

    /**
     * @return {@code true} when no connection is registered
     */
    public final boolean isEmpty() {
        return connections.isEmpty();
    }

    /**
     * @return number of messages captured from all connections
     */
    public final long getReceivedCount() {
        return received.get();
    }

    @Override
    public final void close() {
        clear();
    }

    private void closeConnections() {
        connections.values().forEach(StreamingConnection::close);
        connections.clear();
    }

    private void publish(AbstractMessage message) {
        log.debug("Captured message [{}] on connection [{}]", message.getClass().getSimpleName(),
                message.getConnection());
        testMessages.putMessage(message, true);
        received.incrementAndGet();
    }
}
