package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that closes the connection immediately after the
 * handshake. It covers sending a frame to a connection that is already closed. With the
 * {@code fail} query parameter the callback throws instead of closing the session, so the test
 * client must not hang waiting for a readiness signal.
 */
@SuppressWarnings("deprecation")
public class MiniCloseWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        if (session.getUri() != null && "fail".equals(session.getUri().getQuery())) {
            throw new IllegalStateException("callback failed");
        }
        session.close(CloseStatus.NORMAL);
    }
}
