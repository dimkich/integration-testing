package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.server.WebServerContext;
import lombok.RequiredArgsConstructor;

/**
 * Base class of streaming transports. The template method checks whether the endpoint is
 * configured for the request and lets the concrete transport open its stream.
 */
@RequiredArgsConstructor
public abstract class AbstractStreamRequestHandler implements WebRequestHandler {
    protected final WebServerContext server;

    @Override
    public final boolean handle(WebExchange exchange) {
        if (!supports(exchange)) {
            return false;
        }
        open(exchange);
        return true;
    }

    /**
     * Checks whether this transport serves the request.
     *
     * @param exchange request and its routing context
     * @return {@code true} when the endpoint is configured and the transport protocol matches
     */
    protected abstract boolean supports(WebExchange exchange);

    /**
     * Opens the stream for an already matched request.
     *
     * @param exchange request and its routing context
     */
    protected abstract void open(WebExchange exchange);
}
