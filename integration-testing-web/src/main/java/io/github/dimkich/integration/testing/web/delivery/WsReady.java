package io.github.dimkich.integration.testing.web.delivery;

/**
 * Result of a WebSocket readiness signal.
 *
 * @param sentFrames          number of data frames written by the application during
 *                            {@code afterConnectionEstablished}; negative when the session was
 *                            closed before the callback completed
 * @param inboundInstrumented whether the application reports the end of inbound frame handling,
 *                            so the client may wait for frames it has sent
 */
public record WsReady(long sentFrames, boolean inboundInstrumented) {
}
