package io.github.dimkich.integration.testing.web.embedded;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.nio.ByteBuffer;

/**
 * Binary endpoint of the embedded test application. It echoes binary frames and answers a text
 * frame with a binary JSON message, so the test covers both directions of the binary transport.
 */
@RequiredArgsConstructor
@SuppressWarnings("deprecation")
public class MiniBinaryWebSocketHandler extends AbstractWebSocketHandler {
    private final ObjectMapper objectMapper;

    @Override
    @SneakyThrows
    protected void handleBinaryMessage(@NonNull WebSocketSession session, @NonNull BinaryMessage message) {
        ByteBuffer payload = message.getPayload();
        byte[] bytes = new byte[payload.remaining()];
        payload.get(bytes);
        session.sendMessage(new BinaryMessage(bytes));
    }

    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        ChatMessage incoming = objectMapper.readValue(message.getPayload(), ChatMessage.class);
        byte[] bytes = objectMapper.writeValueAsBytes(new ChatMessage("bin:" + incoming.getText()));
        session.sendMessage(new BinaryMessage(bytes));
    }
}
