package io.github.dimkich.integration.testing.web.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.ExceptionDto;
import io.github.dimkich.integration.testing.web.client.StreamingPayloadDecoder;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.stream.StreamingConnection;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.RequestEntity;

import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Client connection to a WebSocket endpoint of the system under test.
 * <p>
 * The connection coordinates the handshake, the delivery registration, the inbound frame stream
 * and the response wait. Each concern is implemented by a separate collaborator, so this class
 * only owns the connection lifecycle and outbound frame serialization.
 * <p>
 * Every connection sends a unique {@link io.github.dimkich.integration.testing.web.delivery.WsSessionKey}
 * in the handshake, so readiness and delivery state are isolated from other connections to the
 * same endpoint. Frames received after the connection is closed are ignored.
 */
@Slf4j
final class WebSocketConnection implements StreamingConnection {
    private final TestHttpClient client;
    private final String name;
    private final String url;
    private final Duration connectTimeout;
    private final Duration firstFrameTimeout;
    private final ObjectMapper objectMapper;
    private final WsDelivery delivery;
    private final WebSocketHandshake handshake;
    private final WebSocketResponseAwaiter responses = new WebSocketResponseAwaiter();
    private final WebSocketInbound inbound;

    private volatile WsSessionRegistration session;
    private volatile java.net.http.WebSocket webSocket;

    WebSocketConnection(TestHttpClient client, Consumer<AbstractMessage> sink, String name, RequestEntity<?> request,
                        Type dataType, Duration connectTimeout, Duration firstFrameTimeout, WsDelivery delivery) {
        this.client = client;
        this.name = name;
        this.url = request.getUrl().toString();
        this.connectTimeout = connectTimeout;
        this.firstFrameTimeout = firstFrameTimeout;
        this.objectMapper = client.getObjectMapper();
        this.delivery = delivery;
        this.handshake = new WebSocketHandshake(client, request, url, connectTimeout);
        this.inbound = new WebSocketInbound(name, url, sink,
                StreamingPayloadDecoder.of(objectMapper, dataType), responses, this::recordReceived);
    }

    /**
     * Opens the connection and waits until the handshake, the application callback and the
     * initial frames sent by that callback are completed.
     */
    void open() {
        WebSocketHandshake.Prepared prepared = handshake.prepare();
        WsSessionRegistration current = WsSessionRegistration.open(delivery, prepared.path(), name, url);
        session = current;
        boolean success = false;
        try {
            webSocket = handshake.open(prepared, current.key(),
                    new WebSocketFrameListener(inbound, this::closedByPeer, this::failed));
            awaitInitialState(current);
            success = true;
        } finally {
            current.stopWaiting();
            if (!success) {
                close();
            }
        }
    }

    /**
     * Sends a frame into the system under test.
     *
     * @param message frame to send
     */
    void send(WebSocketMessage message) {
        java.net.http.WebSocket current = requireOpen();
        boolean expectResponse = Boolean.TRUE.equals(message.getExpectResponse());
        if (expectResponse) {
            responses.expectResponse();
        }
        WebSocketFrameType frameType = message.effectiveFrameType();
        boolean sent = false;
        try {
            if (frameType == WebSocketFrameType.BINARY) {
                byte[] payload = payloadBytes(message.getPayload());
                current.sendBinary(ByteBuffer.wrap(payload), true).get(connectTimeout.toMillis(),
                        TimeUnit.MILLISECONDS);
            } else {
                String textPayload = message.getPayload() instanceof String string
                        ? string : objectMapper.writeValueAsString(message.getPayload());
                current.sendText(textPayload, true).get(connectTimeout.toMillis(), TimeUnit.MILLISECONDS);
            }
            sent = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WebSocket frame sending was interrupted", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Failed to send a WebSocket frame to " + url, e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize a WebSocket frame for " + url, e);
        } finally {
            if (expectResponse && !sent) {
                responses.abort();
            }
        }
    }

    /**
     * Records a frame sent through this connection when the application has Spring WebSocket
     * instrumentation, so the test can wait until the frame is handled. Native endpoints are not
     * counted.
     */
    void recordClientFrame() {
        WsSessionRegistration current = session;
        if (current != null) {
            current.recordClientFrame();
        }
    }

    @Override
    public String getClientName() {
        return client.getName();
    }

    @Override
    public boolean isOpen() {
        return webSocket != null && !inbound.isClosed();
    }

    /**
     * Waits until the system under test sends a frame after the last inbound frame that declared
     * an expected response.
     *
     * @param timeout maximum wait
     */
    void awaitResponse(Duration timeout) {
        if (!responses.isAwaiting()) {
            return;
        }
        responses.await(timeout, name);
        if (inbound.isClosed() && responses.isAwaiting()) {
            responses.abort();
            throw new IllegalStateException("WebSocket connection [" + name + "] closed before response");
        }
    }

    @Override
    public void close() {
        java.net.http.WebSocket current = webSocket;
        webSocket = null;
        closedByPeer();
        if (current != null) {
            try {
                current.sendClose(java.net.http.WebSocket.NORMAL_CLOSURE, "").get(1, TimeUnit.SECONDS);
            } catch (Exception e) {
                current.abort();
            }
        }
    }

    private void awaitInitialState(WsSessionRegistration current) {
        // afterConnectionEstablished of the application runs after the handshake response. The
        // instrumentation signal arrives when the callback returns and reports how many frames
        // the callback wrote; waiting for them keeps initial frames ordered with the test.
        long timeoutNanos = firstFrameTimeout == null ? 0 : firstFrameTimeout.toNanos();
        long deadline = timeoutNanos <= 0 ? 0 : System.nanoTime() + timeoutNanos;
        long expectedFrames = current.awaitReady(deadline);
        if (expectedFrames < 0) {
            inbound.awaitClosed(deadline);
        } else {
            inbound.awaitFrames(expectedFrames, deadline);
        }
    }

    private void recordReceived() {
        WsSessionRegistration current = session;
        if (current != null) {
            current.recordReceived();
        }
    }

    private void closedByPeer() {
        inbound.markClosed();
        WsSessionRegistration current = session;
        if (current != null) {
            current.close();
        }
    }

    private void failed(Throwable error) {
        if (!inbound.isClosed()) {
            ExceptionDto exception = new ExceptionDto(error);
            log.warn("WebSocket connection [{}] failed: {}", name, exception.getMessage(), error);
        }
        closedByPeer();
    }

    private java.net.http.WebSocket requireOpen() {
        java.net.http.WebSocket current = webSocket;
        if (current == null || inbound.isClosed()) {
            throw new IllegalStateException("WebSocket connection [" + name + "] is not open");
        }
        return current;
    }

    private byte[] payloadBytes(Object payload) throws Exception {
        if (payload instanceof byte[] bytes) {
            return bytes;
        }
        if (payload instanceof ByteBuffer buffer) {
            ByteBuffer copy = buffer.duplicate();
            byte[] bytes = new byte[copy.remaining()];
            copy.get(bytes);
            return bytes;
        }
        return objectMapper.writeValueAsBytes(payload);
    }
}
