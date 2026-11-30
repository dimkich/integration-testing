package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.handler.WebSocketSessionDecorator;

/**
 * Endpoint of the embedded test application that sends the welcome frame through a session
 * decorator. It covers that a frame delegated by the decorator is counted once, otherwise the
 * delivery wait would expect a frame that is never sent.
 */
@SuppressWarnings("deprecation")
public class MiniDecoratedSendWebSocketHandler extends TextWebSocketHandler {
    @Override
    @SneakyThrows
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        WebSocketSession decorated = new WebSocketSessionDecorator(session);
        decorated.sendMessage(new TextMessage("decorated"));
    }
}
