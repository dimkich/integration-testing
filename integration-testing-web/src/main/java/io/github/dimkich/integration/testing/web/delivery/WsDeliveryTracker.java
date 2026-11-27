package io.github.dimkich.integration.testing.web.delivery;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Delivery state of WebSocket connections: readiness signals and frame counters.
 * <p>
 * Instrumentation hooks record what the system under test has written, client connections mark
 * what they have received, and the wait-completion loop blocks until the client catches up.
 * <p>
 * State is kept per test connection. The client sends a {@link WsSessionKey} in the handshake,
 * the application reports it back from the {@code WebSocketSession}, and every frame, readiness
 * signal and inbound handler completion is bound to that key. Two connections to one endpoint
 * therefore never share a watermark, and events of a closed or cleared connection do not leak
 * into the next test part. Inbound handler invocations are counted per thread: a nested chain of
 * handler decorators is one frame, even when a decorator replaces the message object. The
 * readiness signal also tells whether inbound handling is instrumented: a mock server completes
 * the handshake but does not report {@code handleMessage} completions.
 * <p>
 * This class owns the registry and the shared monitor. Per-connection transitions are delegated
 * to {@link WsSession}.
 */
@Slf4j
final class WsDeliveryTracker implements WsDelivery {
    private final DeliveryGate gate = new DeliveryGate();
    private final Map<WsSessionKey, WsSession> sessions = new HashMap<>();
    private final AtomicLong sessionSequence = new AtomicLong();
    private long sentWs;

    @Override
    public WsSessionKey newSessionKey() {
        return new WsSessionKey("ws-" + sessionSequence.incrementAndGet());
    }

    @Override
    public void registerWsSession(WsSessionKey key, String path) {
        synchronized (gate.monitor()) {
            sessions.put(key, new WsSession(path));
        }
    }

    @Override
    public void unregisterWsSession(WsSessionKey key) {
        List<Consumer<WsReady>> callbacks;
        synchronized (gate.monitor()) {
            WsSession session = sessions.remove(key);
            callbacks = session == null ? List.of() : session.takeCallbacksIfPending();
            gate.signal();
        }
        invoke(callbacks, new WsReady(0, false));
    }

    @Override
    public Runnable onWsEstablished(WsSessionKey key, Consumer<WsReady> callback) {
        if (key == null || callback == null) {
            return () -> {
            };
        }
        WsReady ready;
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session == null) {
                return () -> {
                };
            }
            if (!session.hasReady()) {
                session.addCallback(callback);
                return () -> removeWsCallback(key, callback);
            }
            ready = session.ready();
        }
        callback.accept(ready);
        return () -> {
        };
    }

    private void removeWsCallback(WsSessionKey key, Consumer<WsReady> callback) {
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null) {
                session.removeCallback(callback);
            }
        }
    }

    @Override
    public void wsEstablished(WsSessionKey key, long sentFrames, boolean inboundInstrumented) {
        List<Consumer<WsReady>> callbacks = List.of();
        WsReady ready = null;
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null && session.established(sentFrames, inboundInstrumented)) {
                ready = session.ready();
                callbacks = session.drainCallbacks();
                gate.signal();
            }
        }
        if (ready != null) {
            invoke(callbacks, ready);
        }
    }

    @Override
    public void wsSessionClosed(WsSessionKey key) {
        List<Consumer<WsReady>> callbacks = List.of();
        WsReady ready = null;
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session == null) {
                return;
            }
            if (session.markClosed()) {
                ready = session.ready();
                callbacks = session.drainCallbacks();
            }
            log.debug("WebSocket session closed: key={}, pending={}", key.value(), session.pending());
            gate.signal();
        }
        if (ready != null) {
            invoke(callbacks, ready);
        }
    }

    @Override
    public void wsCallbackStarted(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null) {
                session.callbackStarted();
            }
        }
    }

    @Override
    public void wsCallbackFinished(WsSessionKey key, boolean open) {
        if (key == null) {
            return;
        }
        List<Consumer<WsReady>> callbacks = List.of();
        WsReady ready = null;
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null && session.callbackFinished(open)) {
                ready = session.ready();
                callbacks = session.drainCallbacks();
                gate.signal();
            }
        }
        if (ready != null) {
            invoke(callbacks, ready);
        }
    }

    @Override
    public void wsCallbackAborted(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null) {
                session.callbackAborted();
            }
        }
    }

    @Override
    public void recordWsOutbound(WsSessionKey key, boolean controlFrame) {
        synchronized (gate.monitor()) {
            sentWs++;
            if (!controlFrame && key != null) {
                WsSession session = sessions.get(key);
                if (session != null && session.outboundFrame()) {
                    log.debug("WebSocket frame counted: key={}, pending={}, callbackDepth={}",
                            key.value(), session.pending(), session.callbackDepth());
                } else {
                    log.debug("WebSocket frame not counted: key={}, session={}",
                            key.value(), session == null ? "absent" : "closed");
                }
            }
            gate.signal();
        }
    }

    @Override
    public void wsReceived(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session == null) {
                return;
            }
            session.receivedFrame();
            log.debug("WebSocket frame received: key={}, pending={}", key.value(), session.pending());
            gate.signal();
        }
    }

    @Override
    public long sentWs() {
        synchronized (gate.monitor()) {
            return sentWs;
        }
    }

    @Override
    public void recordWsClientFrame(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null && session.clientFrame()) {
                gate.signal();
            }
        }
    }

    @Override
    public void wsHandleStarted(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null) {
                session.handleStarted();
            }
        }
    }

    @Override
    public void wsHandleFinished(WsSessionKey key) {
        if (key == null) {
            return;
        }
        synchronized (gate.monitor()) {
            WsSession session = sessions.get(key);
            if (session != null && session.handleFinished()) {
                gate.signal();
            }
        }
    }

    @Override
    public void awaitWsHandled(long timeoutMs) {
        gate.await(timeoutMs, this::hasPendingHandledFrames, this::handledTimeoutMessage,
                "Interrupted while waiting for handled WebSocket frames", () -> {
                });
    }

    @Override
    public void awaitWs(long timeoutMs) {
        gate.await(timeoutMs, this::hasPendingWs,
                () -> "WebSocket delivery timeout; pending frames: " + pendingWs(),
                "Interrupted while waiting for WebSocket frames",
                this::clampPending);
    }

    @Override
    public void clearWs() {
        List<Consumer<WsReady>> callbacks = new ArrayList<>();
        synchronized (gate.monitor()) {
            for (WsSession session : sessions.values()) {
                callbacks.addAll(session.takeCallbacksIfPending());
            }
            sessions.clear();
            sentWs = 0;
            gate.signal();
        }
        invoke(callbacks, new WsReady(0, false));
    }

    private String handledTimeoutMessage() {
        long sent = 0;
        long handled = 0;
        for (WsSession session : sessions.values()) {
            sent += session.clientFrames();
            handled += session.handledFrames();
        }
        return "WebSocket handling timeout; frames sent by the client: " + sent + ", handled: " + handled;
    }

    private void clampPending() {
        for (WsSession session : sessions.values()) {
            session.clampPending();
        }
    }

    private boolean hasPendingHandledFrames() {
        for (WsSession session : sessions.values()) {
            if (session.hasPendingHandledFrames()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPendingWs() {
        for (WsSession session : sessions.values()) {
            if (session.hasPendingFrames()) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Integer> pendingWs() {
        Map<String, Integer> pending = new HashMap<>();
        sessions.forEach((key, session) -> {
            if (session.hasPendingFrames()) {
                pending.merge(wsPath(session), (int) session.pending(), Integer::sum);
            }
        });
        return pending;
    }

    private static String wsPath(WsSession session) {
        return session.path() == null || session.path().isEmpty() ? "unknown" : session.path();
    }

    private static void invoke(List<Consumer<WsReady>> callbacks, WsReady ready) {
        callbacks.forEach(callback -> callback.accept(ready));
    }
}
