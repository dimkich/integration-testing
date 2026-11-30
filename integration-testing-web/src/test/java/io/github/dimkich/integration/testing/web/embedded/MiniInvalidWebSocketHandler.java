package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that answers the {@code bad} command with a frame
 * which cannot be deserialized into the data type declared by the client and echoes any other
 * frame. Separate responses let the test wait for each frame, so it covers the error path of the
 * client-side payload conversion without depending on delivery timing.
 */
@SuppressWarnings("deprecation")
public class MiniInvalidWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        String payload = "bad".equals(message.getPayload()) ? "not-json" : "echo:" + message.getPayload();
        session.sendMessage(new TextMessage(payload));
    }
}
