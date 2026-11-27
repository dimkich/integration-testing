package io.github.dimkich.integration.testing.web.ws;

import java.nio.ByteBuffer;

/**
 * Type of captured WebSocket frame.
 */
public enum WebSocketFrameType {
    TEXT,
    BINARY;

    /**
     * Resolves the frame type from the payload. Byte arrays and byte buffers are binary, every
     * other payload is sent as text.
     *
     * @param payload frame payload
     * @return frame type
     */
    public static WebSocketFrameType of(Object payload) {
        return payload instanceof byte[] || payload instanceof ByteBuffer ? BINARY : TEXT;
    }
}
