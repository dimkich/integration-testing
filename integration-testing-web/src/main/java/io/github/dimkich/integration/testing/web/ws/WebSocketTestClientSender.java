package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessageSender;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Sends {@link WebSocketMessage} frames declared as inbound messages through a client connection to
 * the system under test. Frames for the mock server are handled by the mock server sender.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class WebSocketTestClientSender implements TestMessageSender {
    private final WebSocketConnections connections;

    @Override
    public boolean canSend(AbstractMessage message) {
        return message instanceof WebSocketMessage webSocket
                && connections.hasRegisteredWebSocket(webSocket.getConnection());
    }

    @Override
    public Object sendInboundMessage(AbstractMessage message) {
        connections.sendWebSocket((WebSocketMessage) message);
        return null;
    }
}
