package io.github.dimkich.integration.testing.web.dispatch;

import java.util.List;

/**
 * Ordered chain of request handlers. Every transport contributes one handler, so new transports
 * are added without changing the dispatcher. The last handler is terminal: it answers every
 * request that the previous handlers did not accept.
 */
public class WebRequestRouter {
    private final List<WebRequestHandler> handlers;

    public WebRequestRouter(List<WebRequestHandler> handlers) {
        this.handlers = handlers;
    }

    /**
     * Routes the request to the first handler that accepts it.
     *
     * @param exchange request and its routing context
     */
    public void route(WebExchange exchange) {
        for (WebRequestHandler handler : handlers) {
            if (handler.handle(exchange)) {
                return;
            }
        }
    }
}
