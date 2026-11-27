package io.github.dimkich.integration.testing.web.server;

/**
 * Instrumentation points of the request lifecycle. {@link #requestStarted()} marks the beginning
 * of an operation (HTTP request, WebSocket upgrade, frame or chunk) and
 * {@link #requestFinished()} marks its completion after the response is written.
 * <p>
 * The methods are intentionally empty: the wait-completion counter is owned by
 * {@code @MethodPairAwait} declared on
 * {@link io.github.dimkich.integration.testing.web.EnableTestWeb}, and the bytecode advice is
 * injected into these two methods. They must not be renamed without updating that pointcut.
 */
@SuppressWarnings("EmptyMethod")
public final class WebServerRuntime {

    /**
     * Marks the beginning of an operation tracked by wait-completion.
     */
    public void requestStarted() {
    }

    /**
     * Marks the completion of an operation tracked by wait-completion.
     */
    public void requestFinished() {
    }
}
