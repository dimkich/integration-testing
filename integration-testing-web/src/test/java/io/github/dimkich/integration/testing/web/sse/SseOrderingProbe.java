package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import io.github.dimkich.integration.testing.web.connection.StreamingConnections;
import lombok.RequiredArgsConstructor;
import org.springframework.http.RequestEntity;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Probe for the ordering of an SSE delivery: the event must be published to the test message queue
 * before the delivery waiting treats it as received.
 */
@RequiredArgsConstructor
public class SseOrderingProbe {
    private static final long WAIT_SECONDS = 5;

    private final StreamingConnections connections;
    private final TestHttpClients clients;

    /**
     * Subscribes to the event stream, pushes an event and holds its publication until the delivery
     * waiting is checked. The waiting must not complete while the publication is held.
     *
     * @return {@code waited} when the waiting blocked until the event was published
     */
    public String receivedOnlyAfterPublish() {
        TestHttpClient client = clients.resolve(null);
        client.exchange(RequestEntity.get(URI.create("/sut/login")).build(), String.class);
        connections.clearSse();
        CountDownLatch publishing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Consumer<AbstractMessage> sink = message -> {
            if (message instanceof Sse sse && "message".equals(sse.getEvent())) {
                publishing.countDown();
                await(release);
            }
        };
        try (SseConnection connection = new SseConnection(client, sink, "ordering",
                RequestEntity.get(URI.create("/sut/sse")).build(), ChatMessage.class,
                Duration.ofSeconds(5), WebDelivery.sseDelivery())) {
            connection.open();
            client.exchange(RequestEntity.post(URI.create("/sut/sse/push"))
                    .body(new ChatMessage("ordered")), String.class);
            if (!await(publishing)) {
                return "not published";
            }
            try {
                WebDelivery.sseDelivery().awaitSse(300);
                return "returned before publishing";
            } catch (IllegalStateException e) {
                // expected: the event is received only after it is published
            } finally {
                release.countDown();
            }
            WebDelivery.sseDelivery().awaitSse(5000);
            return "waited";
        } finally {
            release.countDown();
            connections.clearSse();
        }
    }

    private static boolean await(CountDownLatch latch) {
        try {
            return latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
