package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.client.StreamingPayloadDecoder;
import io.github.dimkich.integration.testing.web.delivery.SseDelivery;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Consumer;

/**
 * Publication of SSE events received from the system under test.
 * <p>
 * The publisher owns the subscription generation and the closing flag. An event is published to
 * the test message queue before it is marked as received, so the delivery wait never completes
 * before the message is visible to the test. Events of a stale generation are dropped.
 */
@Slf4j
final class SseEventPublisher {
    private final String name;
    private final String url;
    private final Consumer<AbstractMessage> sink;
    private final StreamingPayloadDecoder decoder;
    private final SseDelivery delivery;
    private final Object lock = new Object();

    private boolean closing;
    private boolean registered;
    private long epoch;

    SseEventPublisher(String name, String url, Consumer<AbstractMessage> sink, StreamingPayloadDecoder decoder,
                      SseDelivery delivery) {
        this.name = name;
        this.url = url;
        this.sink = sink;
        this.decoder = decoder;
        this.delivery = delivery;
    }

    /**
     * Registers the subscription and starts a new delivery generation.
     */
    void open() {
        synchronized (lock) {
            epoch = delivery.sseOpened();
            registered = true;
        }
    }

    /**
     * Stops publishing and unregisters the subscription.
     */
    void close() {
        synchronized (lock) {
            closing = true;
            if (!registered) {
                return;
            }
            registered = false;
        }
        delivery.sseClosed(epoch);
    }

    /**
     * Publishes one event received from the subscription.
     *
     * @param raw event read from the wire
     */
    void publish(SseRawEvent raw) {
        synchronized (lock) {
            if (closing) {
                return;
            }
            log.debug("SSE event received on [{}]: id={}, event={}", name, raw.id(), raw.event());
            Sse message = new Sse();
            message.setConnection(name);
            message.setUrl(url);
            message.setId(raw.id());
            message.setEvent(raw.event());
            message.setComment(raw.comment());
            if (raw.data() != null) {
                StreamingPayloadDecoder.Decoded decoded = decoder.decode(raw.data());
                message.setData(decoded.payload());
                if (decoded.exception() != null) {
                    message.setException(decoded.exception());
                }
            }
            String id = raw.id();
            if (!delivery.isSseEpoch(epoch)) {
                return;
            }
            // Publish before marking the event as received: the waiting loop must not
            // complete until the message is visible to the test.
            sink.accept(message);
            if (id != null && !id.isEmpty()) {
                delivery.sseReceived(id, epoch);
            }
        }
    }
}
