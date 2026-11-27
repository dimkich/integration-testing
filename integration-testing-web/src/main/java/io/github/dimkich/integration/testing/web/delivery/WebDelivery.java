package io.github.dimkich.integration.testing.web.delivery;

import lombok.experimental.UtilityClass;

/**
 * Static entry point to the streaming delivery state for instrumentation hooks and test probes.
 * <p>
 * Hooks run outside the Spring test context, so they reach the state through static accessors.
 * Runtime collaborators depend on the {@link SseDelivery} and {@link WsDelivery} interfaces; the
 * accessors return the same tracker instances.
 */
@UtilityClass
public final class WebDelivery {
    /**
     * Handshake header carrying the {@link WsSessionKey} of a test WebSocket connection. The
     * application must preserve the header for per-connection delivery tracking.
     */
    public static final String WS_SESSION_HEADER = "X-Integration-Testing-WebSocket-Session";

    private static final SseDeliveryTracker SSE_TRACKER = new SseDeliveryTracker();
    private static final WsDeliveryTracker WS_TRACKER = new WsDeliveryTracker();

    /**
     * Returns the SSE delivery state used by instrumentation hooks.
     *
     * @return SSE delivery state
     */
    public static SseDelivery sseDelivery() {
        return SSE_TRACKER;
    }

    /**
     * Returns the WebSocket delivery state used by instrumentation hooks.
     *
     * @return WebSocket delivery state
     */
    public static WsDelivery wsDelivery() {
        return WS_TRACKER;
    }
}
