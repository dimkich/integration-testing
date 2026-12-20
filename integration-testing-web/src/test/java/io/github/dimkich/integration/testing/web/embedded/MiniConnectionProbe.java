package io.github.dimkich.integration.testing.web.embedded;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import io.github.dimkich.integration.testing.storage.pojo.PojoAccessorService;
import io.github.dimkich.integration.testing.web.connection.StreamingConnections;
import io.github.dimkich.integration.testing.web.client.ClientTransports;
import io.github.dimkich.integration.testing.web.client.InsecureHttpClientFactory;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClientSettings;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.sse.SseConnect;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnect;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.github.dimkich.integration.testing.web.ws.WebSocketFrameType;
import io.github.dimkich.integration.testing.web.ws.WebSocketMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.RequestEntity;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Test helper that calls client connection APIs directly to check failure scenarios which are not
 * described by XML init elements: unknown clients, connections in the MOCK environment, rejected
 * SSE/WebSocket handshakes and a missing active connection.
 */
@Slf4j
@RequiredArgsConstructor
@SuppressWarnings("SameReturnValue")
public class MiniConnectionProbe {
    private static final Duration PROBE_CONNECT_TIMEOUT = Duration.ofSeconds(1);

    private final StreamingConnections connections;
    private final TestHttpClients clients;
    private final WebServerManager manager;
    private final WebConfiguration configuration;

    /**
     * Tries to open an SSE subscription in the MOCK environment.
     *
     * @return error message
     */
    public String sseInMock() {
        return sseMessage();
    }

    /**
     * Tries to subscribe to an endpoint that requires a cookie.
     *
     * @return status of the rejected response or the error message
     */
    public String sseWithoutLogin() {
        try {
            clients.resolve(null).clearCookies();
            connections.sse(sseInit(), null);
            return "opened";
        } catch (IllegalStateException e) {
            Throwable cause = e.getCause();
            String message = cause == null ? null : cause.getMessage();
            return message != null && message.startsWith("status 401") ? "status 401" : e.getMessage();
        }
    }

    /**
     * Tries to open a WebSocket to an endpoint that is not a WebSocket endpoint.
     *
     * @return error message
     */
    public String webSocketHandshakeError() {
        return attempt("opened", () -> connections.webSocket(wsInit("probe-ws", "/mini/fail"), null));
    }

    /**
     * Resolves an unknown client name.
     *
     * @return error message
     */
    public String unknownClient() {
        return attempt("resolved", () -> clients.resolve("unknown"));
    }

    /**
     * Resolves a server that is not configured.
     *
     * @return error message
     */
    public String unknownServer() {
        return attempt("resolved", () -> configuration.server("unknown"));
    }

    /**
     * Resolves a client when several clients are declared and the name is omitted.
     *
     * @return error message
     */
    public String ambiguousClient() {
        return attempt("resolved", () -> clients.resolve(null));
    }

    /**
     * Tries to subscribe to an endpoint that delays its response headers.
     * <p>
     * The connection declaration overrides the client-wide timeout with one second, which is
     * shorter than the two-second server delay, so the test asserts the real timeout error without
     * waiting for the default client timeout.
     *
     * @return error message
     */
    public String sseSlow() {
        return attempt("opened", () -> {
            SseConnect init = sseInit("slow", "/sut/sse-slow");
            init.setConnectTimeout(PROBE_CONNECT_TIMEOUT);
            connections.sse(init, null);
        });
    }

    /**
     * Sends a binary frame with a {@link ByteBuffer} payload.
     *
     * @return sent status
     */
    public String sendByteBuffer() {
        connections.sendWebSocket(expectedFrame("bb", WebSocketFrameType.BINARY,
                ByteBuffer.wrap(new byte[]{1, 2, 3})));
        return "sent";
    }

    /**
     * Sends a binary frame whose payload is a POJO serialized as JSON.
     *
     * @return sent status
     */
    public String sendPojoBinary() {
        connections.sendWebSocket(expectedFrame("bbpojo", WebSocketFrameType.BINARY,
                new ChatMessage("bin")));
        return "sent";
    }

    /**
     * Sends one text message split into two WebSocket fragments within a single test part.
     *
     * @return sent status
     */
    public String sendTwoWatchFrames() {
        sendWatchFrame("watch:alpha");
        sendWatchFrame("watch:beta");
        return "sent";
    }

    /**
     * Opens a WebSocket connection to the TLS mock server using an absolute {@code https} URL.
     *
     * @return opened status or error message
     */
    public String secureWebSocket() {
        String url = manager.getUrl("billingGateway") + "/api/ws/secure";
        return attempt("opened", () -> connections.webSocket(wsInit("secure", url), null));
    }

    /**
     * Opens and closes one secure WebSocket connection before the suite. The first TLS handshake
     * and the first WebSocket upgrade on the mock server pay a cold-start cost that can exceed the
     * client timeout on a loaded machine, so the measured secure handshake must not be the first
     * one. A warm-up failure never fails the suite.
     */
    public void warmUpSecureWebSocket() {
        long start = System.nanoTime();
        String result = "failed";
        try {
            result = secureWebSocket();
            if (!"opened".equals(result)) {
                result = secureWebSocket();
            }
        } catch (RuntimeException e) {
            log.debug("Secure WebSocket warm-up failed", e);
        } finally {
            connections.clearWebSockets();
        }
        log.info("Secure WebSocket warm-up finished with [{}] in {} ms", result,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }

    /**
     * Sends a request through a client whose base URL points to a closed port.
     *
     * @return error message
     */
    public String closedPort() {
        TestHttpClient dead = testClient("dead", "http://127.0.0.1:1");
        return attempt("sent", () -> dead.exchange(RequestEntity.get(URI.create("/probe")).build(),
                String.class));
    }

    /**
     * Posts a request body of the given size to the mock server and returns the response status.
     *
     * @param size body size in bytes
     * @return HTTP status code or error message
     */
    public String requestWithBodySize(String size) {
        HttpClient client = InsecureHttpClientFactory.builder().build();
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(manager.getUrl("billingGateway") + "/api/oversized-probe"))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString("x".repeat(Integer.parseInt(size))))
                .build();
        try {
            return String.valueOf(client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted";
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    /**
     * Opens a WebSocket connection with another client under an already used connection name.
     *
     * @return error message
     */
    public String switchClient() {
        connections.webSocket(clientInit("shared", "testHttpClient", "/sut/ws-binary"), null);
        WebSocketConnect second = clientInit("shared", "admin", "/sut/ws-binary");
        return attempt("switched", () -> connections.webSocket(second, null));
    }

    /**
     * Opens a WebSocket connection using an absolute {@code wss} URL.
     *
     * @return opened status or error message
     */
    public String directWssWebSocket() {
        String url = manager.getUrl("billingGateway").replaceFirst("^https", "wss") + "/api/ws/secure";
        return attempt("opened", () -> connections.webSocket(wsInit("secure-direct", url), null));
    }

    /**
     * Sends a frame to a connection that was already closed by the server.
     *
     * @return error message
     */
    public String sendAfterServerClose() {
        connections.webSocket(wsInit("closed-ws", "/sut/ws-close"), null);
        WebSocketMessage message = new WebSocketMessage();
        message.setConnection("closed-ws");
        return attempt("sent", () -> connections.sendWebSocket(message));
    }

    /**
     * Checks that a connection closed by the server is no longer reported as open.
     *
     * @return {@code true} or {@code false}
     */
    public String closedWebSocketIsOpen() {
        connections.webSocket(wsInit("closed-check", "/sut/ws-close"), null);
        return String.valueOf(connections.hasWebSocket("closed-check"));
    }

    /**
     * Tries to open a WebSocket to an endpoint that delays the handshake.
     * <p>
     * The connection declaration overrides the client-wide timeout with one second, which is
     * shorter than the two-second server delay, so the test asserts the real timeout error without
     * waiting for the default client timeout.
     *
     * @return error message
     */
    public String slowWebSocket() {
        return attempt("opened", () -> {
            WebSocketConnect init = wsInit("slow-ws", "/sut/ws-slow");
            init.setConnectTimeout(PROBE_CONNECT_TIMEOUT);
            connections.webSocket(init, null);
        });
    }

    /**
     * Sends a binary frame whose payload cannot be serialized.
     *
     * @return error message
     */
    public String unserializableFrame() {
        WebSocketMessage message = frame("bbser", WebSocketFrameType.BINARY, new BrokenPayload());
        message.setExpectResponse(true);
        return attempt("sent", () -> connections.sendWebSocket(message));
    }

    /**
     * Sends a request through a client whose embedded base URL cannot be resolved.
     *
     * @return error message
     */
    public String missingBaseUrl() {
        TestHttpClient client = testClient("no-base", "");
        return attempt("sent", () -> client.exchange(RequestEntity.get(URI.create("/probe")).build(),
                String.class));
    }

    /**
     * Clears all connections and checks that delivery waiting does nothing without connections.
     *
     * @return waited status
     */
    public String awaitWithoutConnections() {
        connections.clear();
        connections.awaitSent();
        return "waited";
    }

    /**
     * Clears all connections and delivery state left by direct probe calls.
     *
     * @return cleared status
     */
    public String clearConnections() {
        connections.clear();
        return "cleared";
    }

    /**
     * Checks whether an SSE connection with the given name is open.
     *
     * @param connection connection name
     * @return {@code true} or {@code false}
     */
    public String sseOpen(String connection) {
        return String.valueOf(connections.hasSse(connection));
    }

    /**
     * Checks whether a WebSocket connection with the given name is open.
     *
     * @param connection connection name
     * @return {@code true} or {@code false}
     */
    public String webSocketOpen(String connection) {
        return String.valueOf(connections.hasWebSocket(connection));
    }

    /**
     * Returns the connection registries and delivery state summary.
     *
     * @return {@code none/open}, pending SSE ids and sent WebSocket frames
     */
    public String connectionState() {
        return (connections.hasNoConnections() ? "none" : "open")
                + ":" + WebDelivery.sseDelivery().pendingSse()
                + ":" + WebDelivery.wsDelivery().sentWs();
    }

    /**
     * Pushes an event to a named multi-stream SSE endpoint.
     *
     * @param name stream name
     * @param text message text
     * @return response body
     */
    public String pushMultiSse(String name, String text) {
        return clients.resolve(null).exchange(RequestEntity
                .post(URI.create("/sut/sse-multi/" + name + "/push"))
                .body(new ChatMessage(text)), String.class).getBody();
    }

    /**
     * Tries to open an SSE declaration without a request through the connection registry.
     *
     * @return error message
     */
    public String emptySseInit() {
        try {
            connections.sse(new SseConnect(), null);
            return "opened";
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /**
     * Tries to open a WebSocket declaration without a request through the connection registry.
     *
     * @return error message
     */
    public String emptyWebSocketInit() {
        try {
            connections.webSocket(new WebSocketConnect(), null);
            return "opened";
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /**
     * Clears cookies of every declared client.
     *
     * @return cleared status
     */
    public String clearCookiesAll() {
        clients.clearCookies();
        return "cleared";
    }

    /**
     * Opens a WebSocket connection after the client's {@code resolve} method is stubbed to throw
     * an {@link InterruptedException}.
     *
     * @return error message
     */
    public String interruptedHandshake() {
        return attempt("opened", () -> connections.webSocket(
                wsInit("interrupted-ws", "/sut/ws-binary"), null), true, connections::clear);
    }

    /**
     * Sends a frame whose serialization is stubbed to throw. The payload text selects the
     * configured exception.
     *
     * @param text payload text
     * @return error message
     */
    public String sendFailing(String text) {
        return attempt("sent", () -> connections.sendWebSocket(
                frame("send-fail", null, new ChatMessage(text))), true, connections::clear);
    }

    /**
     * Sends an HTTP request after interrupting the current thread.
     *
     * @return error message with the server port normalized
     */
    public String interruptedHttp() {
        Thread.currentThread().interrupt();
        String result = attempt("sent", () -> clients.resolve(null)
                .exchange(RequestEntity.get(URI.create("/sut/sse-slow")).build(), String.class),
                true, null);
        return result.replaceAll("http://localhost:\\d+", "http://localhost");
    }

    /**
     * Opens an SSE subscription after interrupting the current thread.
     *
     * @return error message
     */
    public String interruptedSse() {
        Thread.currentThread().interrupt();
        return attempt("opened", () -> connections.sse(sseInit(), null), true, connections::clear);
    }

    /**
     * Sends a frame that expects a response to an endpoint that never answers.
     *
     * @return error message
     */
    public String awaitResponseTimeout() {
        sendExpectingResponse();
        return attempt("delivered", connections::awaitSent, false, connections::clear);
    }

    /**
     * Sends a frame that expects a response, interrupts the current thread and waits.
     *
     * @return error message
     */
    public String interruptedResponseWait() {
        sendExpectingResponse();
        Thread.currentThread().interrupt();
        return attempt("delivered", connections::awaitSent, true, connections::clear);
    }

    /**
     * Creates a client while {@link javax.net.ssl.SSLContext#getInstance(String)} is stubbed to
     * fail.
     *
     * @return error message
     */
    public String sslContextFailure() {
        return attempt("created", () -> testClient("ssl", "http://127.0.0.1:1"), false, null);
    }

    /**
     * Checks the empty-id branches of the SSE watermark.
     *
     * @return pending ids after clearing
     */
    public String sseWatermarkChecks() {
        WebDelivery.sseDelivery().clearSse();
        long epoch = WebDelivery.sseDelivery().sseOpened();
        WebDelivery.sseDelivery().recordSse(null);
        WebDelivery.sseDelivery().recordSse("");
        WebDelivery.sseDelivery().sseReceived(null, epoch);
        WebDelivery.sseDelivery().sseReceived("", epoch);
        WebDelivery.sseDelivery().sseClosed(epoch);
        return String.valueOf(WebDelivery.sseDelivery().pendingSse());
    }

    /**
     * Waits for an SSE event that was recorded but never received.
     *
     * @return error message
     */
    public String sseWatermarkTimeout() {
        WebDelivery.sseDelivery().clearSse();
        long epoch = WebDelivery.sseDelivery().sseOpened();
        WebDelivery.sseDelivery().recordSse("pending");
        return attempt("received", () -> WebDelivery.sseDelivery().awaitSse(100), false, () -> {
            WebDelivery.sseDelivery().sseClosed(epoch);
            WebDelivery.sseDelivery().clearSse();
        });
    }

    /**
     * Interrupts the current thread while waiting for an SSE event.
     *
     * @return error message
     */
    public String sseWatermarkInterrupted() {
        WebDelivery.sseDelivery().clearSse();
        long epoch = WebDelivery.sseDelivery().sseOpened();
        WebDelivery.sseDelivery().recordSse("pending");
        Thread.currentThread().interrupt();
        return attempt("received", () -> WebDelivery.sseDelivery().awaitSse(1000), false,
                () -> {
                    clearInterrupt();
                    WebDelivery.sseDelivery().sseClosed(epoch);
                    WebDelivery.sseDelivery().clearSse();
                });
    }

    /**
     * Checks that a late event received from a closed SSE generation does not remove a pending
     * event of the next generation.
     *
     * @return pending event ids
     */
    public String sseLateEventAfterClear() {
        WebDelivery.sseDelivery().clearSse();
        long stale = WebDelivery.sseDelivery().sseOpened();
        WebDelivery.sseDelivery().clearSse();
        long current = WebDelivery.sseDelivery().sseOpened();
        WebDelivery.sseDelivery().recordSse("event");
        boolean accepted = WebDelivery.sseDelivery().sseReceived("event", stale);
        String pending = String.valueOf(WebDelivery.sseDelivery().pendingSse());
        WebDelivery.sseDelivery().sseClosed(current);
        WebDelivery.sseDelivery().clearSse();
        return accepted ? "accepted" : pending;
    }

    /**
     * Checks the WebSocket sent-frame counter after clearing.
     *
     * @return sent frame count
     */
    public String wsWatermarkChecks() {
        WebDelivery.wsDelivery().clearWs();
        return String.valueOf(WebDelivery.wsDelivery().sentWs());
    }

    /**
     * Clears the WebSocket state after recording a frame and checks that the frame is no longer
     * awaited.
     *
     * @return {@code delivered}
     */
    public String wsWatermarkCleared() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsOutbound(key, false);
        WebDelivery.wsDelivery().clearWs();
        WebDelivery.wsDelivery().awaitWs(0);
        return "delivered";
    }

    /**
     * Checks that a pending frame of a session closed by the application is not awaited.
     *
     * @return {@code closed}
     */
    public String wsClosedSessionNotAwaited() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsOutbound(key, false);
        WebDelivery.wsDelivery().wsSessionClosed(key);
        WebDelivery.wsDelivery().awaitWs(0);
        return "closed";
    }

    /**
     * Waits for a WebSocket frame that was recorded but never received.
     *
     * @return error message
     */
    public String wsWatermarkTimeout() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsOutbound(key, false);
        return attempt("delivered", () -> WebDelivery.wsDelivery().awaitWs(100), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Interrupts the current thread while waiting for WebSocket frames.
     *
     * @return error message
     */
    public String wsWatermarkInterrupted() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsOutbound(key, false);
        Thread.currentThread().interrupt();
        return attempt("delivered", () -> WebDelivery.wsDelivery().awaitWs(1000), false,
                () -> {
                    clearInterrupt();
                    WebDelivery.wsDelivery().clearWs();
                });
    }

    /**
     * Waits for a client frame that the application has never handled.
     *
     * @return error message
     */
    public String wsHandlingTimeout() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsClientFrame(key);
        return attempt("handled", () -> WebDelivery.wsDelivery().awaitWsHandled(0), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Interrupts the current thread while waiting for a client frame to be handled.
     *
     * @return error message
     */
    public String wsHandlingInterrupted() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsClientFrame(key);
        Thread.currentThread().interrupt();
        return attempt("handled", connections::awaitWsHandled, false,
                () -> {
                    clearInterrupt();
                    WebDelivery.wsDelivery().clearWs();
                });
    }

    /**
     * Checks that a late frame received from a closed WebSocket connection does not remove a
     * pending frame of the next connection.
     *
     * @return error message
     */
    public String wsLateFrameAfterClear() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey stale = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(stale, "/probe");
        WebDelivery.wsDelivery().unregisterWsSession(stale);
        WsSessionKey current = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(current, "/probe");
        WebDelivery.wsDelivery().recordWsOutbound(current, false);
        WebDelivery.wsDelivery().wsReceived(stale);
        return attempt("delivered", () -> WebDelivery.wsDelivery().awaitWs(0), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Checks that two connections to one endpoint have independent readiness signals.
     *
     * @return {@code isolated} or {@code leaked}
     */
    public String wsEstablishedPerSession() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey first = WebDelivery.wsDelivery().newSessionKey();
        WsSessionKey second = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(first, "/probe");
        WebDelivery.wsDelivery().registerWsSession(second, "/probe");
        AtomicLong firstFrames = new AtomicLong(Long.MIN_VALUE);
        AtomicLong secondFrames = new AtomicLong(Long.MIN_VALUE);
        WebDelivery.wsDelivery().onWsEstablished(first, ready -> firstFrames.set(ready.sentFrames()));
        WebDelivery.wsDelivery().onWsEstablished(second, ready -> secondFrames.set(ready.sentFrames()));
        WebDelivery.wsDelivery().wsEstablished(first, 2, true);
        boolean isolated = firstFrames.get() == 2 && secondFrames.get() == Long.MIN_VALUE;
        WebDelivery.wsDelivery().wsEstablished(second, 0, true);
        boolean both = firstFrames.get() == 2 && secondFrames.get() == 0;
        WebDelivery.wsDelivery().clearWs();
        return isolated && both ? "isolated" : "leaked";
    }

    /**
     * Checks that a handler completion from a cleared connection does not count as handled in the
     * next test part.
     *
     * @return error message
     */
    public String lateHandledAfterClear() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey stale = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(stale, "/probe");
        WebDelivery.wsDelivery().wsHandleStarted(stale);
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey current = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(current, "/probe");
        WebDelivery.wsDelivery().recordWsClientFrame(current);
        WebDelivery.wsDelivery().wsHandleFinished(stale);
        return attempt("handled", () -> WebDelivery.wsDelivery().awaitWsHandled(0), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Checks that nested handleMessage invocations of one inbound frame, such as a chain of handler
     * decorators, are counted once. The second client frame must still be awaited; an extra handled
     * count would let the wait pass before the frame is processed.
     *
     * @return error message of the wait for the second frame
     */
    public String wrappedMessageHandledOnce() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().recordWsClientFrame(key);
        WebDelivery.wsDelivery().wsHandleStarted(key);
        WebDelivery.wsDelivery().wsHandleStarted(key);
        WebDelivery.wsDelivery().wsHandleFinished(key);
        WebDelivery.wsDelivery().wsHandleFinished(key);
        WebDelivery.wsDelivery().recordWsClientFrame(key);
        return attempt("awaited", () -> WebDelivery.wsDelivery().awaitWsHandled(0), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Opens two connections to one endpoint concurrently. The first callback waits until the
     * second one starts, so the readiness signal of the first connection must not complete the
     * second one.
     *
     * @return {@code fast} or the timeout description
     */
    public String concurrentReady() {
        MiniReadyWebSocketHandler.reset();
        connections.clearWebSockets();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        long start = System.nanoTime();
        try {
            Future<?> first = executor.submit(() -> connections.webSocket(
                    wsInit("ready-a", "/sut/ws-ready?frames=2&order=first"), null));
            Future<?> second = executor.submit(() -> connections.webSocket(
                    wsInit("ready-b", "/sut/ws-ready?frames=0&order=second"), null));
            await(first);
            await(second);
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            return millis < 1500 ? "fast" : "slow:" + millis;
        } catch (RuntimeException e) {
            return e.getMessage();
        } finally {
            executor.shutdownNow();
            connections.clearWebSockets();
        }
    }

    private static void await(Future<?> future) {
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while opening a WebSocket connection", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(cause.getMessage(), cause);
        } catch (TimeoutException e) {
            throw new IllegalStateException("WebSocket connection opening timed out", e);
        }
    }

    /**
     * Sends a WebSocket frame without an active connection.
     *
     * @return error message
     */
    public String sendWebSocketWithoutConnection() {
        return attempt("sent", () -> connections.sendWebSocket(new WebSocketMessage()));
    }

    /**
     * Opens a WebSocket connection to an endpoint that rejects the handshake.
     *
     * @return response status from the error message
     */
    public String webSocketHandshakeRejected() {
        String result = attempt("connected", () -> connections.webSocket(
                wsInit("rejected", "/sut/ws-reject"), null));
        return result.contains("status 401") ? "401" : result;
    }

    /**
     * Waits for a response of a connection that the server closes after the first frame.
     *
     * @return error message
     */
    public String expectResponseOnClosed() {
        String opened = attempt("opened", () -> connections.webSocket(
                wsInit("closed-response", "/sut/ws-close-on-message"), null));
        if (!"opened".equals(opened)) {
            return opened;
        }
        String sent = attempt("sent", () -> connections.sendWebSocket(
                expectedFrame("closed-response", WebSocketFrameType.TEXT, "close")));
        if (!"sent".equals(sent)) {
            return sent;
        }
        return attempt("responded", connections::awaitSent);
    }

    /**
     * Calls WebSocket delivery methods with a null session key.
     *
     * @return {@code ignored}
     */
    public String wsNullKeyIgnored() {
        WebDelivery.wsDelivery().clearWs();
        WebDelivery.wsDelivery().wsEstablished(null, 0, false);
        WebDelivery.wsDelivery().recordWsOutbound(null, false);
        WebDelivery.wsDelivery().wsReceived(null);
        WebDelivery.wsDelivery().recordWsClientFrame(null);
        WebDelivery.wsDelivery().wsHandleStarted(null);
        WebDelivery.wsDelivery().wsHandleFinished(null);
        WebDelivery.wsDelivery().wsCallbackStarted(null);
        WebDelivery.wsDelivery().wsCallbackFinished(null, true);
        WebDelivery.wsDelivery().wsCallbackAborted(null);
        WebDelivery.wsDelivery().wsSessionClosed(null);
        WebDelivery.wsDelivery().onWsEstablished(null, ready -> {
        }).run();
        return "ignored";
    }

    /**
     * Calls WebSocket delivery methods for a session that is not registered.
     *
     * @return {@code ignored}
     */
    public String wsUnknownSessionIgnored() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().onWsEstablished(key, ready -> {
        }).run();
        WebDelivery.wsDelivery().wsEstablished(key, 0, false);
        WebDelivery.wsDelivery().wsSessionClosed(key);
        return "ignored";
    }

    /**
     * Calls the readiness callback immediately when the connection is already established.
     *
     * @return {@code ready}
     */
    public String wsReadyCallback() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        AtomicLong frames = new AtomicLong(-1);
        WebDelivery.wsDelivery().onWsEstablished(key, ready -> frames.set(ready.sentFrames()));
        WebDelivery.wsDelivery().wsEstablished(key, 2, false);
        AtomicBoolean repeated = new AtomicBoolean();
        WebDelivery.wsDelivery().onWsEstablished(key, ready -> repeated.set(true));
        WebDelivery.wsDelivery().unregisterWsSession(key);
        return frames.get() == 2 && repeated.get() ? "ready" : frames.get() + ":" + repeated.get();
    }

    /**
     * Waits for a frame of a session without an endpoint path.
     *
     * @return error message
     */
    public String wsEmptyPathTimeout() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "");
        WebDelivery.wsDelivery().recordWsOutbound(key, false);
        return attempt("delivered", () -> WebDelivery.wsDelivery().awaitWs(0), false, WebDelivery.wsDelivery()::clearWs);
    }

    /**
     * Calls the established-callback and closed-session delivery methods.
     *
     * @return {@code ok}
     */
    public String wsCallbackStates() {
        WebDelivery.wsDelivery().clearWs();
        WsSessionKey key = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(key, "/probe");
        WebDelivery.wsDelivery().wsCallbackStarted(key);
        WebDelivery.wsDelivery().wsCallbackFinished(key, true);
        WebDelivery.wsDelivery().wsCallbackStarted(key);
        WebDelivery.wsDelivery().wsCallbackAborted(key);
        WebDelivery.wsDelivery().wsCallbackFinished(key, false);
        WsSessionKey closed = WebDelivery.wsDelivery().newSessionKey();
        WebDelivery.wsDelivery().registerWsSession(closed, "/probe");
        WebDelivery.wsDelivery().wsSessionClosed(closed);
        WebDelivery.wsDelivery().recordWsClientFrame(closed);
        WebDelivery.wsDelivery().unregisterWsSession(closed);
        WebDelivery.wsDelivery().unregisterWsSession(key);
        return "ok";
    }

    private static String attempt(String success, Runnable action) {
        return attempt(success, action, false, null);
    }

    /**
     * Runs an action and converts an expected failure into the message asserted by XML tests.
     */
    private static String attempt(String success, Runnable action, boolean clearInterruptOnFailure,
                                  Runnable cleanup) {
        try {
            action.run();
            return success;
        } catch (IllegalStateException e) {
            if (clearInterruptOnFailure) {
                clearInterrupt();
            }
            return e.getMessage();
        } finally {
            if (cleanup != null) {
                cleanup.run();
            }
        }
    }

    private void sendWatchFrame(String payload) {
        WebSocketMessage message = frame("watch-many", WebSocketFrameType.TEXT, payload);
        connections.sendWebSocket(message);
    }

    private void sendExpectingResponse() {
        connections.sendWebSocket(expectedFrame("silent", null, "ping"));
    }

    private String sseMessage() {
        return attempt("opened", () -> connections.sse(sseInit(), null));
    }

    private static SseConnect sseInit() {
        return sseInit("probe", "/sut/sse");
    }

    private static SseConnect sseInit(String connection, String path) {
        SseConnect init = new SseConnect();
        init.setConnection(connection);
        init.setRequest(new RequestEntity<>(HttpMethod.GET, URI.create(path)));
        return init;
    }

    private static WebSocketConnect wsInit(String connection, String path) {
        return clientInit(connection, null, path);
    }

    private static WebSocketConnect clientInit(String connection, String client, String path) {
        WebSocketConnect init = new WebSocketConnect();
        init.setConnection(connection);
        if (client != null) {
            init.setClient(client);
        }
        init.setRequest(new RequestEntity<>(HttpMethod.GET, URI.create(path)));
        return init;
    }

    private static WebSocketMessage frame(String connection, WebSocketFrameType type, Object payload) {
        WebSocketMessage message = new WebSocketMessage();
        message.setConnection(connection);
        if (type != null) {
            message.setFrameType(type);
        }
        message.setPayload(payload);
        return message;
    }

    private static WebSocketMessage expectedFrame(String connection, WebSocketFrameType type, Object payload) {
        WebSocketMessage message = frame(connection, type, payload);
        message.setExpectResponse(true);
        return message;
    }

    private static TestHttpClient testClient(String name, String baseUrl) {
        TestHttpClientSettings settings = new TestHttpClientSettings(name, true, true, baseUrl,
                new MockEnvironment(), new ObjectMapper(), List.of(),
                new FieldExclusionProcessor(new PojoAccessorService()).compile(null),
                new FieldExclusionProcessor(new PojoAccessorService()).compile(null),
                ClientTransports.embedded(Duration.ofSeconds(1)));
        return new TestHttpClient(settings);
    }

    private static void clearInterrupt() {
        if (Thread.interrupted()) {
            log.debug("Cleared the interrupt flag of the test thread");
        }
    }

    /**
     * Payload whose serialization always fails.
     */
    private static class BrokenPayload {
        @SuppressWarnings("unused")
        public String getValue() {
            throw new IllegalStateException("broken payload");
        }
    }
}
