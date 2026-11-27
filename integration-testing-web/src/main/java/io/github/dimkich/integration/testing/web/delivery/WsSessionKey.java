package io.github.dimkich.integration.testing.web.delivery;

/**
 * Identifier of one WebSocket connection of the test client.
 * <p>
 * The key is sent in the handshake request and read back from the application's
 * {@code WebSocketSession}, so delivery state of two connections to the same endpoint never mixes.
 *
 * @param value key value, also used as the handshake header value
 */
public record WsSessionKey(String value) {

    /**
     * Creates a session key.
     *
     * @param value non-empty key value
     */
    public WsSessionKey {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("WebSocket session key must not be empty");
        }
    }
}
