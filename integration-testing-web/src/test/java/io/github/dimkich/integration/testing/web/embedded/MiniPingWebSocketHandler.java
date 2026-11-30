package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.nio.ByteBuffer;

/**
 * Endpoint of the embedded test application that sends a ping followed by a welcome frame. It
 * covers the pong response of the test WebSocket client.
 */
@SuppressWarnings("deprecation")
public class MiniPingWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        session.sendMessage(new PingMessage(ByteBuffer.wrap(new byte[]{1})));
        session.sendMessage(new TextMessage("pinged"));
    }
}
