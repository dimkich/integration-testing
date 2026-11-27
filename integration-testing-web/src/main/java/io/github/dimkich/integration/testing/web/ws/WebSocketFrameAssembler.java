package io.github.dimkich.integration.testing.web.ws;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * Assembles fragmented WebSocket frames into one payload. Complete frames are returned to the
 * connection, incomplete chunks stay in the buffer until the final fragment arrives.
 */
final class WebSocketFrameAssembler {
    private final StringBuilder text = new StringBuilder();
    private final ByteArrayOutputStream binary = new ByteArrayOutputStream();

    /**
     * Appends a text fragment.
     *
     * @param chunk fragment data
     * @param last  whether this fragment completes the frame
     * @return complete payload, or {@code null} when more fragments are expected
     */
    String appendText(CharSequence chunk, boolean last) {
        text.append(chunk);
        if (!last) {
            return null;
        }
        String payload = text.toString();
        text.setLength(0);
        return payload;
    }

    /**
     * Appends a binary fragment.
     *
     * @param chunk fragment data
     * @param last  whether this fragment completes the frame
     * @return complete payload, or {@code null} when more fragments are expected
     */
    byte[] appendBinary(ByteBuffer chunk, boolean last) {
        byte[] bytes = new byte[chunk.remaining()];
        chunk.get(bytes);
        binary.write(bytes, 0, bytes.length);
        if (!last) {
            return null;
        }
        byte[] payload = binary.toByteArray();
        binary.reset();
        return payload;
    }
}
