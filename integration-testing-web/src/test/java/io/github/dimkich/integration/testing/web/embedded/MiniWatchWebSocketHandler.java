package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Endpoint of the embedded test application that maintains real subscription state: a frame
 * {@code watch:topic} subscribes the session, {@code stop:topic} removes it. {@link #push} publishes
 * into a topic, so a test can observe whether the frame has already been handled. No delays or
 * helper threads are involved.
 */
@SuppressWarnings("deprecation")
public class MiniWatchWebSocketHandler extends TextWebSocketHandler {
    private final Map<String, Set<WebSocketSession>> subscriptions = new ConcurrentHashMap<>();

    @Override
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        String payload = message.getPayload();
        int separator = payload.indexOf(':');
        if (separator < 0) {
            return;
        }
        String command = payload.substring(0, separator);
        String topic = payload.substring(separator + 1);
        if ("watch".equals(command)) {
            subscriptions.computeIfAbsent(topic, key -> ConcurrentHashMap.newKeySet()).add(session);
        } else if ("stop".equals(command)) {
            Set<WebSocketSession> sessions = subscriptions.get(topic);
            if (sessions != null) {
                sessions.remove(session);
            }
        }
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        subscriptions.values().forEach(sessions -> sessions.remove(session));
    }

    /**
     * Sends a payload to every session subscribed to the topic.
     *
     * @param topic   subscription topic
     * @param payload frame payload
     */
    @SneakyThrows
    public void push(String topic, String payload) {
        Set<WebSocketSession> sessions = subscriptions.get(topic);
        if (sessions == null) {
            return;
        }
        for (WebSocketSession session : sessions) {
            session.sendMessage(new TextMessage(payload));
        }
    }
}
