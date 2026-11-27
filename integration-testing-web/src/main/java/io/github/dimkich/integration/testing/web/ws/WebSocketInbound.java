package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.client.StreamingPayloadDecoder;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Inbound side of one test WebSocket connection: frame assembly, decoding, publication and the
 * counters used by the opening sequence.
 * <p>
 * Received frames are published before the delivery counter is updated, so a waiting test never
 * observes a frame as received before the message is visible in the test message queue.
 */
@Slf4j
final class WebSocketInbound {
    private final String name;
    private final String url;
    private final Consumer<AbstractMessage> sink;
    private final StreamingPayloadDecoder decoder;
    private final WebSocketResponseAwaiter responses;
    private final Runnable onReceived;
    private final WebSocketFrameAssembler assembler = new WebSocketFrameAssembler();
    private final Object receiveLock = new Object();

    private long receivedFrames;
    private volatile boolean closed;

    WebSocketInbound(String name, String url, Consumer<AbstractMessage> sink, StreamingPayloadDecoder decoder,
                     WebSocketResponseAwaiter responses, Runnable onReceived) {
        this.name = name;
        this.url = url;
        this.sink = sink;
        this.decoder = decoder;
        this.responses = responses;
        this.onReceived = onReceived;
    }

    void onText(CharSequence data, boolean last) {
        String payload = assembler.appendText(data, last);
        if (payload != null) {
            log.debug("WebSocket frame received on [{}]: {}", name, payload);
            publishFrame(WebSocketFrameType.TEXT, payload);
        }
    }

    void onBinary(ByteBuffer data, boolean last) {
        byte[] payload = assembler.appendBinary(data, last);
        if (payload != null) {
            publishFrame(WebSocketFrameType.BINARY, payload);
        }
    }

    boolean isClosed() {
        return closed;
    }

    void markClosed() {
        synchronized (receiveLock) {
            closed = true;
            receiveLock.notifyAll();
        }
        responses.cancel();
    }

    /**
     * Waits until the expected number of initial frames is received or the connection closes.
     *
     * @param expectedFrames number of frames written during the application callback
     * @param deadline       deadline in {@link System#nanoTime()} units
     */
    void awaitFrames(long expectedFrames, long deadline) {
        if (expectedFrames <= 0) {
            return;
        }
        synchronized (receiveLock) {
            while (receivedFrames < expectedFrames && !closed) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    log.debug("WebSocket connection [{}] received {} of {} initial frame(s)", name,
                            receivedFrames, expectedFrames);
                    return;
                }
                try {
                    receiveLock.wait(Math.max(1, TimeUnit.NANOSECONDS.toMillis(left)));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("WebSocket connection to " + url + " was interrupted", e);
                }
            }
        }
    }

    /**
     * Waits until the connection is closed by the server or by the client.
     *
     * @param deadline deadline in {@link System#nanoTime()} units
     */
    void awaitClosed(long deadline) {
        synchronized (receiveLock) {
            while (!closed) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    log.debug("WebSocket connection [{}] was not closed in time", name);
                    return;
                }
                try {
                    receiveLock.wait(Math.max(1, TimeUnit.NANOSECONDS.toMillis(left)));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("WebSocket connection to " + url + " was interrupted", e);
                }
            }
        }
    }

    private void publishFrame(WebSocketFrameType frameType, Object payload) {
        if (closed) {
            log.debug("Ignoring WebSocket frame received after close on [{}]", name);
            return;
        }
        WebSocketMessage message = new WebSocketMessage();
        message.setConnection(name);
        message.setUrl(url);
        message.setFrameType(frameType);
        StreamingPayloadDecoder.Decoded decoded = decoder.decode(payload);
        message.setPayload(decoded.payload());
        if (decoded.exception() != null) {
            message.setException(decoded.exception());
        }
        synchronized (receiveLock) {
            if (closed) {
                log.debug("Ignoring WebSocket frame received after close on [{}]", name);
                return;
            }
            sink.accept(message);
            responses.frameReceived();
            receivedFrames++;
            onReceived.run();
            receiveLock.notifyAll();
        }
    }
}
