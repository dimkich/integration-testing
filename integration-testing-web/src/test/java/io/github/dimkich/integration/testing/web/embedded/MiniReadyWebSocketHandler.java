package io.github.dimkich.integration.testing.web.embedded;

import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Test endpoint whose welcome frames and callback order are controlled by query parameters. It
 * lets a test open two connections to one endpoint concurrently and check that each connection
 * receives its own readiness signal.
 */
@Slf4j
@SuppressWarnings("deprecation")
public class MiniReadyWebSocketHandler extends TextWebSocketHandler {
    private static volatile CountDownLatch secondEntered = new CountDownLatch(1);
    private static volatile CountDownLatch firstDone = new CountDownLatch(1);

    /**
     * Resets the gates for the next concurrent open.
     */
    public static synchronized void reset() {
        secondEntered = new CountDownLatch(1);
        firstDone = new CountDownLatch(1);
    }

    @Override
    @SneakyThrows
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        String query = session.getUri() == null ? null : session.getUri().getQuery();
        int frames = frames(query);
        String order = param(query, "order");
        CountDownLatch second = secondEntered;
        CountDownLatch done = firstDone;
        if ("first".equals(order)) {
            if (!second.await(2, TimeUnit.SECONDS)) {
                log.debug("Second connection did not start in time");
            }
            send(session, frames);
            done.countDown();
        } else if ("second".equals(order)) {
            second.countDown();
            if (!done.await(2, TimeUnit.SECONDS)) {
                log.debug("First connection did not finish in time");
            }
            send(session, frames);
        } else {
            send(session, frames);
        }
    }

    private static void send(WebSocketSession session, int frames) throws Exception {
        for (int i = 1; i <= frames; i++) {
            session.sendMessage(new TextMessage("welcome-" + i));
        }
    }

    private static int frames(String query) {
        String value = param(query, "frames");
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String param(String query, String name) {
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int separator = pair.indexOf('=');
            if (separator >= 0 && name.equals(pair.substring(0, separator))) {
                return pair.substring(separator + 1);
            }
        }
        return null;
    }
}
