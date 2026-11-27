package io.github.dimkich.integration.testing.web.ws;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Waits for a frame written by the system under test after an inbound frame that declared an
 * expected response.
 * <p>
 * At most one response is awaited at a time: a new expectation replaces the previous latch, which
 * matches the request/response style of test WebSocket messages.
 */
final class WebSocketResponseAwaiter {
    private volatile boolean awaiting;
    private volatile CountDownLatch latch = new CountDownLatch(0);

    /**
     * Starts waiting for the next received frame.
     */
    void expectResponse() {
        latch = new CountDownLatch(1);
        awaiting = true;
    }

    /**
     * Records a received frame and completes the current expectation.
     */
    void frameReceived() {
        if (awaiting) {
            awaiting = false;
            latch.countDown();
        }
    }

    /**
     * Abandons the expectation because the frame was not sent.
     */
    void abort() {
        awaiting = false;
        latch.countDown();
    }

    /**
     * Releases a waiting thread when the connection is closed. The expectation itself stays
     * active, so {@code awaitResponse} reports that the connection closed before the response.
     */
    void cancel() {
        latch.countDown();
    }

    boolean isAwaiting() {
        return awaiting;
    }

    /**
     * Waits until a frame is received.
     *
     * @param timeout        maximum wait
     * @param connectionName connection name used in the timeout diagnostic
     */
    void await(Duration timeout, String connectionName) {
        try {
            if (!latch.await(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IllegalStateException("WebSocket response timeout on connection ["
                        + connectionName + "]");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for a WebSocket response", e);
        }
    }
}
