package io.github.dimkich.integration.testing.web.embedded;

import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Endpoint of the embedded test application that always fails while handling a frame. It covers
 * that an inbound frame is reported as handled even when {@code handleMessage} throws, so the
 * test does not hang waiting for the barrier.
 */
@SuppressWarnings("deprecation")
public class MiniThrowingWebSocketHandler extends TextWebSocketHandler {
    private final AtomicInteger attempts = new AtomicInteger();

    /**
     * Returns the number of frames that reached the handler.
     *
     * @return handled frame count
     */
    public int getAttempts() {
        return attempts.get();
    }

    @Override
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        attempts.incrementAndGet();
        throw new IllegalStateException("frame handling failed");
    }
}
