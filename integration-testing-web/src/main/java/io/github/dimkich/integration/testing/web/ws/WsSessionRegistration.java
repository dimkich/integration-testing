package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Registration of one test WebSocket connection in the delivery state.
 * <p>
 * The registration owns the session key, the readiness future and the instrumented flag. The
 * readiness signal arrives when the application returns from {@code afterConnectionEstablished};
 * a connection closed by the application before that signal completes the wait with a negative
 * frame count.
 */
@Slf4j
final class WsSessionRegistration {
    private final WsDelivery delivery;
    private final WsSessionKey key;
    private final CompletableFuture<Long> ready;
    private final Runnable removeCallback;
    private final AtomicBoolean inboundInstrumented;
    private final String name;
    private final String url;

    private WsSessionRegistration(WsDelivery delivery, WsSessionKey key, CompletableFuture<Long> ready,
                                  Runnable removeCallback, AtomicBoolean inboundInstrumented, String name,
                                  String url) {
        this.delivery = delivery;
        this.key = key;
        this.ready = ready;
        this.removeCallback = removeCallback;
        this.inboundInstrumented = inboundInstrumented;
        this.name = name;
        this.url = url;
    }

    /**
     * Registers a connection that is about to be opened.
     *
     * @param delivery delivery state
     * @param path     endpoint path used in diagnostics
     * @param name     connection name used in diagnostics
     * @param url      endpoint URL used in diagnostics
     * @return registration
     */
    static WsSessionRegistration open(WsDelivery delivery, String path, String name, String url) {
        WsSessionKey key = delivery.newSessionKey();
        delivery.registerWsSession(key, path);
        CompletableFuture<Long> ready = new CompletableFuture<>();
        AtomicBoolean inboundInstrumented = new AtomicBoolean();
        Runnable removeCallback = delivery.onWsEstablished(key, established -> {
            inboundInstrumented.set(established.inboundInstrumented());
            ready.complete(established.sentFrames());
        });
        return new WsSessionRegistration(delivery, key, ready, removeCallback, inboundInstrumented, name, url);
    }

    WsSessionKey key() {
        return key;
    }

    /**
     * Waits for the application readiness signal.
     *
     * @param deadline deadline in {@link System#nanoTime()} units, zero means no wait
     * @return number of frames written during the callback, or a negative value when the
     *         connection was closed before the callback completed
     */
    long awaitReady(long deadline) {
        if (deadline == 0) {
            return 0;
        }
        try {
            return ready.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            log.debug("No WebSocket readiness signal on [{}]", name);
            return 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WebSocket connection to " + url + " was interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("WebSocket connection to " + url + " failed", e.getCause());
        }
    }

    /**
     * Removes the readiness callback that has not fired yet.
     */
    void stopWaiting() {
        removeCallback.run();
    }

    void recordReceived() {
        delivery.wsReceived(key);
    }

    void recordClientFrame() {
        if (inboundInstrumented.get()) {
            delivery.recordWsClientFrame(key);
        }
    }

    /**
     * Completes a pending readiness wait and unregisters the connection.
     */
    void close() {
        ready.complete(0L);
        removeCallback.run();
        delivery.unregisterWsSession(key);
    }
}
