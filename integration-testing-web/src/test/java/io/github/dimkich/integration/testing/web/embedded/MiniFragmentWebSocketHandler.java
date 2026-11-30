package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that answers with one text message split into two
 * WebSocket fragments. It covers the assembly of fragmented frames by the test WebSocket client.
 */
@SuppressWarnings("deprecation")
public class MiniFragmentWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        String payload = "echo:" + message.getPayload();
        int middle = payload.length() / 2;
        session.sendMessage(new TextMessage(payload.substring(0, middle), false));
        session.sendMessage(new TextMessage(payload.substring(middle), true));
    }
}
