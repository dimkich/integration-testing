package io.github.dimkich.integration.testing.web.embedded;

import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/**
 * Decorator that replaces the message object before delegating. It covers that one inbound frame
 * is counted as handled once even when the handler chain does not share the message instance.
 */
@SuppressWarnings("deprecation")
public class MiniWrappingWebSocketHandler extends WebSocketHandlerDecorator {

    /**
     * Creates the decorator.
     *
     * @param delegate handler that receives the replaced message
     */
    public MiniWrappingWebSocketHandler(WebSocketHandler delegate) {
        super(delegate);
    }

    @Override
    public void handleMessage(@NonNull WebSocketSession session, @NonNull WebSocketMessage<?> message)
            throws Exception {
        WebSocketMessage<?> replacement = message instanceof TextMessage text
                ? new TextMessage(text.getPayload()) : message;
        super.handleMessage(session, replacement);
    }
}
