package io.github.dimkich.integration.testing.web.delivery;

import java.util.function.Consumer;

/**
 * Delivery state of WebSocket connections used by the test client and wait-completion.
 * <p>
 * Instrumentation hooks reach the same state through the static {@link WebDelivery} facade, which
 * exists because hooks run outside the Spring test context. Runtime collaborators depend on this
 * interface instead.
 */
public interface WsDelivery {

    /**
     * Creates a unique key of a WebSocket connection.
     *
     * @return session key
     */
    WsSessionKey newSessionKey();

    /**
     * Registers an open WebSocket connection.
     *
     * @param key  session key sent in the handshake
     * @param path endpoint path used in diagnostics
     */
    void registerWsSession(WsSessionKey key, String path);

    /**
     * Removes a WebSocket connection state.
     *
     * @param key session key
     */
    void unregisterWsSession(WsSessionKey key);

    /**
     * Registers a callback invoked when the connection completes the handshake and the application
     * has finished {@code afterConnectionEstablished}.
     *
     * @param key      session key
     * @param callback action receiving the readiness result
     * @return action that removes the registration
     */
    Runnable onWsEstablished(WsSessionKey key, Consumer<WsReady> callback);

    /**
     * Signals that a connection completed the application's {@code afterConnectionEstablished}
     * callback.
     *
     * @param key                 session key
     * @param sentFrames          number of frames sent by the application during the callback
     * @param inboundInstrumented whether the application reports inbound handler completions
     */
    void wsEstablished(WsSessionKey key, long sentFrames, boolean inboundInstrumented);

    /**
     * Marks a WebSocket session as closed by the application.
     *
     * @param key session key
     */
    void wsSessionClosed(WsSessionKey key);

    /**
     * Marks the beginning of an application's {@code afterConnectionEstablished} callback.
     *
     * @param key session key
     */
    void wsCallbackStarted(WsSessionKey key);

    /**
     * Signals the completion of an application's {@code afterConnectionEstablished} callback.
     *
     * @param key  session key
     * @param open whether the session is still open after the callback
     */
    void wsCallbackFinished(WsSessionKey key, boolean open);

    /**
     * Clears the callback state when the application's {@code afterConnectionEstablished}
     * callback failed.
     *
     * @param key session key
     */
    void wsCallbackAborted(WsSessionKey key);

    /**
     * Records one WebSocket frame written by the system under test.
     *
     * @param key          session key, may be {@code null} for an untracked session
     * @param controlFrame whether the frame is a control frame
     */
    void recordWsOutbound(WsSessionKey key, boolean controlFrame);

    /**
     * Records one WebSocket frame received by the test client.
     *
     * @param key session key
     */
    void wsReceived(WsSessionKey key);

    /**
     * Records one WebSocket frame sent by the test client.
     *
     * @param key session key
     */
    void recordWsClientFrame(WsSessionKey key);

    /**
     * Marks the beginning of a Spring {@code WebSocketHandler.handleMessage} invocation.
     *
     * @param key session key
     */
    void wsHandleStarted(WsSessionKey key);

    /**
     * Marks the end of a Spring {@code WebSocketHandler.handleMessage} invocation.
     *
     * @param key session key
     */
    void wsHandleFinished(WsSessionKey key);

    /**
     * Waits until every frame sent by the test client has been handled by the application.
     *
     * @param timeoutMs maximum wait in milliseconds
     */
    void awaitWsHandled(long timeoutMs);

    /**
     * Waits until the client has received every data frame written by the system under test.
     *
     * @param timeoutMs maximum wait in milliseconds
     */
    void awaitWs(long timeoutMs);

    /**
     * Returns the number of WebSocket frames written by the system under test.
     *
     * @return sent frame count
     */
    long sentWs();

    /**
     * Clears WebSocket delivery state.
     */
    void clearWs();
}
