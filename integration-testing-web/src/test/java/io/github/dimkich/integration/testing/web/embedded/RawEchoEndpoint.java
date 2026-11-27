package io.github.dimkich.integration.testing.web.embedded;

import jakarta.websocket.OnMessage;
import jakarta.websocket.server.ServerEndpoint;

/**
 * Native WebSocket endpoint that is not a Spring {@code WebSocketHandler}. It stays silent when
 * the connection is opened, so the test client falls back to the first-frame timeout, and echoes
 * text messages.
 */
@ServerEndpoint("/sut/raw-ws")
public class RawEchoEndpoint {
    /**
     * Echoes a text message.
     *
     * @param message received text
     * @return prefixed text
     */
    @OnMessage
    public String echo(String message) {
        return "echo:" + message;
    }
}
