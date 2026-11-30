package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that sends no initial frame and echoes text payloads
 * without JSON conversion. It covers string payloads and the absence of a welcome frame.
 */
@SuppressWarnings("deprecation")
public class MiniRawWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        session.sendMessage(new TextMessage("echo:" + message.getPayload()));
    }
}
