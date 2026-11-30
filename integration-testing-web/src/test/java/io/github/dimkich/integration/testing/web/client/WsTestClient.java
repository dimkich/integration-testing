package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.web.server.WebServerManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * JDK WebSocket client used as the system under test in web module tests.
 */
@Slf4j
@RequiredArgsConstructor
public class WsTestClient {
    private final WebServerManager manager;
    private final BlockingQueue<Object> messages = new LinkedBlockingQueue<>();
    private volatile WebSocket webSocket;
    private volatile CountDownLatch pong = new CountDownLatch(1);

    /**
     * Opens and closes one WebSocket connection before the suite. The first TLS handshake and the
     * first WebSocket upgrade on the mock server pay a cold-start cost that can exceed the connect
     * timeout on a loaded machine, so the measured secure handshake must not be the first one.
     * A warm-up failure never fails the suite.
     *
     * @param server mock server name
     * @param path   WebSocket endpoint path
     */
    public void warmUp(String server, String path) {
        long start = System.nanoTime();
        boolean opened;
        try {
            opened = connectWithRetry(server, path);
        } finally {
            try {
                close();
            } catch (RuntimeException e) {
                log.debug("WebSocket warm-up close failed", e);
            }
        }
        log.info("WebSocket warm-up finished with [{}] in {} ms", opened ? "opened" : "failed",
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }

    private boolean connectWithRetry(String server, String path) {
        try {
            connect(server, path);
            return true;
        } catch (RuntimeException e) {
            log.debug("WebSocket warm-up failed", e);
        }
        try {
            connect(server, path);
            return true;
        } catch (RuntimeException e) {
            log.debug("WebSocket warm-up retry failed", e);
            return false;
        }
    }

    public void connect(String server, String path) {
        String url = manager.getUrl(server).replaceFirst("^http", "ws") + path;
        webSocket = client().newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .buildAsync(URI.create(url), new Listener())
                .join();
    }

    public String handshakeVersion(String server, String path, String version) {
        URI base = URI.create(manager.getUrl(server));
        String key = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4, 5, 6, 7, 8,
                9, 10, 11, 12, 13, 14, 15, 16});
        String handshake = "GET " + path + " HTTP/1.1\r\n"
                + "Host: " + base.getHost() + ":" + base.getPort() + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: " + version + "\r\n\r\n";
        try (Socket socket = new Socket(base.getHost(), base.getPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(handshake.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                    StandardCharsets.US_ASCII));
            String statusLine = reader.readLine();
            if (statusLine == null) {
                throw new IllegalStateException("WebSocket handshake response is empty");
            }
            String[] parts = statusLine.split(" ");
            return parts.length > 1 ? parts[1] : statusLine;
        } catch (IOException e) {
            throw new IllegalStateException("WebSocket handshake failed", e);
        }
    }

    public String connectExpectError(String server, String path) {
        String url = manager.getUrl(server).replaceFirst("^http", "ws") + path;
        try {
            client().newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .buildAsync(URI.create(url), new Listener())
                    .join();
            return "connected";
        } catch (Exception e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return cause.getClass().getSimpleName();
        }
    }

    public void sendText(String text) {
        WebSocket socket = requireSocket();
        pong = new CountDownLatch(1);
        socket.sendText(text, true).join();
        awaitPong(socket);
    }

    public void sendBinary(byte[] bytes) {
        WebSocket socket = requireSocket();
        pong = new CountDownLatch(1);
        socket.sendBinary(java.nio.ByteBuffer.wrap(bytes), true).join();
        awaitPong(socket);
    }

    /**
     * Sends an unsolicited pong frame to the mock server.
     */
    public void sendPong() {
        requireSocket().sendPong(java.nio.ByteBuffer.wrap(new byte[]{1})).join();
    }

    /**
     * Sends one text message split into two WebSocket fragments.
     *
     * @param first  first fragment
     * @param second final fragment
     */
    public void sendTextFragmented(String first, String second) {
        WebSocket socket = requireSocket();
        pong = new CountDownLatch(1);
        socket.sendText(first, false).join().sendText(second, true).join();
        awaitPong(socket);
    }

    private void awaitPong(WebSocket socket) {
        socket.sendPing(java.nio.ByteBuffer.wrap(new byte[]{1})).join();
        try {
            if (!pong.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("WebSocket pong timeout");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for WebSocket pong", e);
        }
    }

    public String awaitText() {
        Object message = awaitMessage();
        if (!(message instanceof String text)) {
            throw new IllegalStateException("Expected text WebSocket frame but got " + message.getClass());
        }
        return text;
    }

    public byte[] awaitBinary() {
        Object message = awaitMessage();
        if (!(message instanceof byte[] bytes)) {
            throw new IllegalStateException("Expected binary WebSocket frame but got " + message.getClass());
        }
        return bytes;
    }

    public void close() {
        WebSocket socket = webSocket;
        if (socket == null) {
            return;
        }
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
        webSocket = null;
    }

    private Object awaitMessage() {
        try {
            Object message = messages.poll(10, TimeUnit.SECONDS);
            if (message == null) {
                throw new IllegalStateException("WebSocket message timeout");
            }
            return message;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for WebSocket message", e);
        }
    }

    private WebSocket requireSocket() {
        if (webSocket == null) {
            throw new IllegalStateException("WebSocket is not connected");
        }
        return webSocket;
    }

    private class Listener implements WebSocket.Listener {
        private final ByteArrayOutputStream binary = new ByteArrayOutputStream();

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            messages.add(data.toString());
            socket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket socket, java.nio.ByteBuffer data, boolean last) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            binary.write(bytes, 0, bytes.length);
            if (last) {
                messages.add(binary.toByteArray());
                binary.reset();
            }
            socket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onPong(WebSocket socket, java.nio.ByteBuffer message) {
            pong.countDown();
            socket.request(1);
            return null;
        }
    }

    private static HttpClient client() {
        return InsecureHttpClientFactory.builder().build();
    }
}
