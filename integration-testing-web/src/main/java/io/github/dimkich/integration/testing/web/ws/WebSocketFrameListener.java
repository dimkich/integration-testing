package io.github.dimkich.integration.testing.web.ws;

import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/**
 * JDK listener of one test WebSocket connection. It forwards frames to the inbound side and
 * reports connection termination to the owning connection.
 */
final class WebSocketFrameListener implements WebSocket.Listener {
    private final WebSocketInbound inbound;
    private final Runnable onClosed;
    private final Consumer<Throwable> onError;

    WebSocketFrameListener(WebSocketInbound inbound, Runnable onClosed, Consumer<Throwable> onError) {
        this.inbound = inbound;
        this.onClosed = onClosed;
        this.onError = onError;
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        inbound.onText(data, last);
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
        inbound.onBinary(data, last);
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onPing(WebSocket webSocket, ByteBuffer message) {
        webSocket.sendPong(message).thenRun(() -> webSocket.request(1));
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        onClosed.run();
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        onError.accept(error);
    }
}
