package io.github.dimkich.integration.testing.web.dispatch;

/**
 * Handles one aspect of an incoming web request. Handlers are tried in order; the first one
 * that reports the request as handled stops the chain.
 */
public interface WebRequestHandler {

    /**
     * Tries to handle the request.
     *
     * @param exchange request and its routing context
     * @return {@code true} when the request is fully handled
     */
    boolean handle(WebExchange exchange);
}
