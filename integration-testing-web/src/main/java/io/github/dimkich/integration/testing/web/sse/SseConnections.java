package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.delivery.SseDelivery;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectionRegistry;
import io.github.dimkich.integration.testing.web.stream.StreamingConnection;
import org.springframework.http.RequestEntity;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * SSE subscriptions of the test client. Owns the subscriptions, publishes received events as
 * {@link Sse} messages and clears the SSE delivery state together with the subscriptions.
 * <p>
 * Subscriptions are declared by {@code SseConnect} initialization elements and are bound to one
 * client declared by {@link io.github.dimkich.integration.testing.web.EnableTestWeb}. When several
 * clients are declared, the connection element specifies the client by name.
 */
public class SseConnections extends AbstractConnectionRegistry<SseConnection> {
    private final Duration defaultConnectTimeout;
    private final SseDelivery delivery;

    /**
     * Creates the SSE connection registry.
     *
     * @param clients        clients declared by the test
     * @param testMessages   captured message queue
     * @param connectTimeout default connection timeout
     * @param delivery       delivery state shared with instrumentation hooks
     */
    public SseConnections(TestHttpClients clients, TestMessages testMessages, Duration connectTimeout,
                          SseDelivery delivery) {
        super(clients, testMessages, "SSE", SseConnection.class);
        this.defaultConnectTimeout = connectTimeout;
        this.delivery = delivery;
    }

    /**
     * Opens or replaces an SSE subscription.
     *
     * @param init     connection declaration
     * @param dataType type of the event data, may be {@code null}
     */
    public void sse(SseConnect init, Type dataType) {
        open(init, dataType);
    }

    /**
     * Closes all SSE connections and clears their delivery state.
     */
    public void clearSse() {
        clear();
    }

    @Override
    protected StreamingConnection openConnection(TestHttpClient client, Consumer<AbstractMessage> sink,
                                                 String connection, RequestEntity<?> request, Type dataType,
                                                 Duration connectTimeout) {
        SseConnection next = new SseConnection(client, sink, connection, request, dataType,
                connectTimeout == null ? defaultConnectTimeout : connectTimeout, delivery);
        next.open();
        return next;
    }

    @Override
    protected void replace(String connection, StreamingConnection previous, TestHttpClient client) {
        super.replace(connection, previous, client);
        connection(previous).awaitClosed(defaultConnectTimeout);
    }

    @Override
    protected void clearDeliveryState() {
        delivery.clearSse();
    }
}
