package io.github.dimkich.integration.testing.web.dispatch;

import io.netty.handler.codec.http.HttpResponseStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Terminal handler: reports an unmatched request and responds with {@code 404}.
 */
@Slf4j
@RequiredArgsConstructor
public class NotFoundHandler implements WebRequestHandler {
    private static final int MAX_LOG_BODY = 4096;

    private final HttpResponseSender responseSender;

    @Override
    public boolean handle(WebExchange exchange) {
        log.warn("No web stub matched {} {} on server [{}]", exchange.method(), exchange.path(),
                exchange.serverName());
        if (log.isDebugEnabled()) {
            log.debug("Unmatched request: method={}, uri={}, headers={}, body={}", exchange.method(),
                    exchange.path(), exchange.requestHeaders(), body(exchange.requestBodyText()));
        }
        responseSender.sendStatus(exchange, HttpResponseStatus.NOT_FOUND);
        return true;
    }

    private String body(String body) {
        if (body.length() > MAX_LOG_BODY) {
            return body.substring(0, MAX_LOG_BODY) + "...";
        }
        return body;
    }
}
