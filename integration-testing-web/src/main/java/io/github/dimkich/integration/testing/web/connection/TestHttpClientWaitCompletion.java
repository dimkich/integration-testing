package io.github.dimkich.integration.testing.web.connection;

import io.github.dimkich.integration.testing.wait.completion.WaitCompletion;
import lombok.RequiredArgsConstructor;

/**
 * Waits until the client has received every tracked event the system under test has already
 * written through SSE or WebSocket connections and, when {@code await-handled-frames} is enabled,
 * until the application has handled every tracked frame sent by the test client.
 * <p>
 * A tracked event or frame written by the system under test is recorded by an instrumentation hook
 * (Spring {@code SseEmitter} and Spring WebSocket are supported out of the box), so the wait is
 * event driven and has no fixed delays. SSE events without an id and native WebSocket frames are
 * not tracked. When {@code await-handled-frames} is enabled, Spring WebSocket also reports when
 * {@code handleMessage} returns, so the next test action starts only after the application has
 * processed the frame. Work that the handler passes to an executor must still be covered by a
 * wait-completion annotation such as {@code @QueueLikeAwait}.
 */
@RequiredArgsConstructor
public class TestHttpClientWaitCompletion implements WaitCompletion {
    private final StreamingConnections connections;
    private long lastReceived;

    @Override
    public void start() {
        lastReceived = connections.getReceivedCount();
    }

    @Override
    public boolean awaitAndCheckActivity() {
        if (connections.hasNoConnections()) {
            return false;
        }
        connections.awaitSent();
        long received = connections.getReceivedCount();
        boolean activity = received != lastReceived;
        lastReceived = received;
        return activity;
    }
}
