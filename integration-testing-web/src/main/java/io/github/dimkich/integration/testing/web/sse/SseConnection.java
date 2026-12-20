package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.client.StreamingPayloadDecoder;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.delivery.SseDelivery;
import io.github.dimkich.integration.testing.web.stream.StreamingConnection;
import org.springframework.http.RequestEntity;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * Client subscription to a Server-Sent Events endpoint of the system under test.
 * <p>
 * The connection coordinates the HTTP subscription and the event publisher. The subscription is
 * defined by an ordinary {@link RequestEntity}, so headers, cookies and authorization are handled
 * exactly like for HTTP calls. Received events are published as {@link Sse} messages.
 * <p>
 * Each subscription belongs to a delivery generation. Events received after the subscription is
 * closed or after the generation is cleared are ignored.
 */
final class SseConnection implements StreamingConnection {
    private final TestHttpClient client;
    private final SseEventPublisher publisher;
    private final SseSubscription subscription;

    SseConnection(TestHttpClient client, Consumer<AbstractMessage> sink, String name, RequestEntity<?> request,
                  Type dataType, Duration connectTimeout, SseDelivery delivery) {
        this.client = client;
        this.publisher = new SseEventPublisher(name, request.getUrl().toString(), sink,
                StreamingPayloadDecoder.of(client.getObjectMapper(), dataType), delivery);
        this.subscription = new SseSubscription(client, request, name, connectTimeout,
                publisher::publish, publisher::close);
    }

    /**
     * Opens the subscription and waits until the server has sent the response headers.
     */
    void open() {
        publisher.open();
        try {
            subscription.start();
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    /**
     * Waits until the connection is closed by the server or by the client.
     *
     * @param timeout maximum wait
     */
    void awaitClosed(Duration timeout) {
        subscription.awaitClosed(timeout);
    }

    @Override
    public boolean isOpen() {
        return subscription.isOpen();
    }

    @Override
    public String getClientName() {
        return client.getName();
    }

    @Override
    public void close() {
        subscription.close();
    }
}
