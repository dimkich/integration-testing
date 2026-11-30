package io.github.dimkich.integration.testing.web.embedded;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * WebSocket endpoint of the embedded test application. It reports the session cookie in the
 * welcome frame and echoes text frames, so tests cover the handshake request, the shared cookie
 * store and the message exchange.
 */
@RequiredArgsConstructor
@SuppressWarnings("deprecation")
public class MiniWebSocketHandler extends TextWebSocketHandler {
    private final ObjectMapper objectMapper;

    @Override
    @SneakyThrows
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        String cookie = session.getHandshakeHeaders().getFirst(HttpHeaders.COOKIE);
        String value = cookie != null && cookie.contains("session=abc") ? "session=abc" : "session=none";
        send(session, new ChatMessage(value));
    }

    @Override
    @SneakyThrows
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        ChatMessage incoming = objectMapper.readValue(message.getPayload(), ChatMessage.class);
        send(session, new ChatMessage("echo:" + incoming.getText()));
    }

    private void send(WebSocketSession session, ChatMessage message) throws Exception {
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(message)));
    }
}
