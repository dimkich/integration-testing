package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that closes the connection after the first inbound
 * frame. It covers waiting for a response of a connection that the server has already closed.
 */
@SuppressWarnings("deprecation")
public class MiniCloseOnMessageWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        session.close(CloseStatus.NORMAL);
    }
}
