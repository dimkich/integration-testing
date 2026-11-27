package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import lombok.RequiredArgsConstructor;

/**
 * Writes an HTTP response and marks the end of the tracked request lifecycle.
 */
@RequiredArgsConstructor
public class HttpResponseSender {
    private static final byte[] EMPTY_BODY = new byte[0];

    private final HttpResponseFactory responseFactory;

    /**
     * Sends an empty response with the given status.
     *
     * @param exchange request exchange
     * @param status   HTTP status
     */
    public void sendStatus(WebExchange exchange, HttpResponseStatus status) {
        boolean keepAlive = exchange.keepAlive();
        FullHttpResponse response = responseFactory.create(status, EMPTY_BODY, keepAlive);
        send(exchange, response, keepAlive);
    }

    /**
     * Sends an empty {@code 500 Internal Server Error} response when the exchange could not be
     * built. Used by the dispatcher to report a failure before routing starts.
     *
     * @param ctx     channel context
     * @param request original request, used to resolve keep-alive
     * @param server  target server
     */
    void sendInternalServerError(ChannelHandlerContext ctx, FullHttpRequest request, WebServerContext server) {
        boolean keepAlive = HttpUtil.isKeepAlive(request);
        FullHttpResponse response = responseFactory.create(HttpResponseStatus.INTERNAL_SERVER_ERROR, EMPTY_BODY,
                keepAlive);
        send(ctx, response, keepAlive, server);
    }

    /**
     * Sends the response immediately.
     *
     * @param exchange  request exchange
     * @param response  response to send
     * @param keepAlive whether the connection should stay open
     */
    public void send(WebExchange exchange, FullHttpResponse response, boolean keepAlive) {
        send(exchange.ctx(), response, keepAlive, exchange.server());
    }

    private void send(ChannelHandlerContext ctx, FullHttpResponse response, boolean keepAlive,
                      WebServerContext server) {
        if (!ctx.channel().isActive()) {
            server.requestFinished();
            return;
        }
        ChannelFuture future = ctx.writeAndFlush(response);
        future.addListener(result -> {
            server.requestFinished();
            if (!keepAlive || !result.isSuccess()) {
                ctx.close();
            }
        });
    }
}
