package io.github.dimkich.integration.testing.web.delivery;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Delivery state of one test WebSocket connection.
 * <p>
 * The state is guarded by the monitor of {@link WsDeliveryTracker}; the tracker is the only
 * caller. Every transition is a method of this class, so the invariants of readiness, frame
 * counting and callback registration are kept in one place.
 */
final class WsSession {
    private final String path;
    private final List<Consumer<WsReady>> callbacks = new ArrayList<>();
    /**
     * Nesting of instrumented {@code handleMessage} calls per thread. A handler decorator may
     * replace the message object before delegating, so the inbound frame is identified by the call
     * chain rather than by the message instance. The outermost call owns the frame and reports it
     * as handled when the whole chain returns.
     */
    private final Map<Thread, Integer> handleDepth = new IdentityHashMap<>();
    private int callbackDepth;
    private long callbackFrames;
    private long pending;
    private long clientFrames;
    private long handledFrames;
    private WsReady ready;
    private boolean closed;

    WsSession(String path) {
        this.path = path;
    }

    String path() {
        return path;
    }

    WsReady ready() {
        return ready;
    }

    boolean hasReady() {
        return ready != null;
    }

    long pending() {
        return pending;
    }

    long clientFrames() {
        return clientFrames;
    }

    long handledFrames() {
        return handledFrames;
    }

    int callbackDepth() {
        return callbackDepth;
    }

    void addCallback(Consumer<WsReady> callback) {
        callbacks.add(callback);
    }

    void removeCallback(Consumer<WsReady> callback) {
        callbacks.remove(callback);
    }

    /**
     * Returns the callbacks waiting for a readiness signal when it has not arrived yet. Callbacks
     * of a connection that is already ready have been invoked immediately and are not returned.
     *
     * @return callbacks to invoke with a closed result
     */
    List<Consumer<WsReady>> takeCallbacksIfPending() {
        return ready == null ? drainCallbacks() : List.of();
    }

    /**
     * Removes and returns every waiting callback.
     *
     * @return waiting callbacks
     */
    List<Consumer<WsReady>> drainCallbacks() {
        List<Consumer<WsReady>> drained = new ArrayList<>(callbacks);
        callbacks.clear();
        return drained;
    }

    /**
     * Records the readiness signal of the application.
     *
     * @param sentFrames          frames written during {@code afterConnectionEstablished}
     * @param inboundInstrumented whether inbound handler completions are reported
     * @return {@code true} when the signal was accepted
     */
    boolean established(long sentFrames, boolean inboundInstrumented) {
        if (ready != null) {
            return false;
        }
        ready = new WsReady(sentFrames, inboundInstrumented);
        return true;
    }

    /**
     * Marks the connection as closed and completes a pending readiness wait with a closed result.
     *
     * @return {@code true} when a new readiness result was produced
     */
    boolean markClosed() {
        closed = true;
        handleDepth.clear();
        if (ready != null) {
            return false;
        }
        ready = new WsReady(-1, false);
        return true;
    }

    void callbackStarted() {
        if (callbackDepth == 0) {
            callbackFrames = 0;
        }
        callbackDepth++;
    }

    /**
     * Records the end of the {@code afterConnectionEstablished} callback.
     *
     * @param open whether the session is still open
     * @return {@code true} when a new readiness result was produced
     */
    boolean callbackFinished(boolean open) {
        if (callbackDepth > 0) {
            callbackDepth--;
        }
        if (callbackDepth > 0 || ready != null) {
            return false;
        }
        ready = new WsReady(open ? Math.max(0, callbackFrames) : -1, true);
        return true;
    }

    void callbackAborted() {
        if (callbackDepth > 0) {
            callbackDepth--;
        }
        if (callbackDepth == 0) {
            callbackFrames = 0;
        }
    }

    /**
     * Records one data frame written by the application.
     *
     * @return {@code true} when the frame was counted
     */
    boolean outboundFrame() {
        if (closed) {
            return false;
        }
        pending++;
        if (callbackDepth > 0) {
            callbackFrames++;
        }
        return true;
    }

    void receivedFrame() {
        // The client may receive a frame before its write hook runs; the counter is allowed to
        // go negative and is clamped by the tracker after the wait.
        pending--;
    }

    /**
     * Records one frame sent by the test client.
     *
     * @return {@code true} when the frame was counted
     */
    boolean clientFrame() {
        if (closed) {
            return false;
        }
        clientFrames++;
        return true;
    }

    void handleStarted() {
        handleDepth.merge(Thread.currentThread(), 1, Integer::sum);
    }

    /**
     * Records the end of a {@code handleMessage} invocation.
     *
     * @return {@code true} when the frame was counted as handled
     */
    boolean handleFinished() {
        Integer depth = handleDepth.get(Thread.currentThread());
        if (depth == null) {
            // The invocation started on another thread, so this thread has no nesting
            // information. Count the frame on its own instead of losing the completion.
            return countHandled();
        }
        if (depth > 1) {
            handleDepth.put(Thread.currentThread(), depth - 1);
            return false;
        }
        handleDepth.remove(Thread.currentThread());
        return countHandled();
    }

    boolean hasPendingHandledFrames() {
        return !closed && handledFrames < clientFrames;
    }

    boolean hasPendingFrames() {
        return !closed && pending > 0;
    }

    void clampPending() {
        if (pending < 0) {
            pending = 0;
        }
    }

    private boolean countHandled() {
        if (closed) {
            return false;
        }
        handledFrames++;
        return true;
    }
}
