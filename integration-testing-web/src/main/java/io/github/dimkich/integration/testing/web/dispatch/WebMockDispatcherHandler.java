package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty entry point: starts request accounting, builds the exchange and delegates routing to the
 * configured {@link WebRequestRouter}.
 */
@Slf4j
public class WebMockDispatcherHandler extends SimpleChannelInboundHandler<FullHttpRequest> {
    private final WebServerContext server;
    private final WebRequestRouter router;
    private final HttpResponseSender responseSender;

    public WebMockDispatcherHandler(WebServerContext server, WebRequestRouter router,
                                    HttpResponseSender responseSender) {
        super(false);
        this.server = server;
        this.router = router;
        this.responseSender = responseSender;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        server.requestStarted();
        try {
            QueryStringDecoder uri = new QueryStringDecoder(request.uri());
            WebExchange exchange = new WebExchange(server, ctx, request, uri, request.content().nioBuffer());
            router.route(exchange);
        } catch (Exception e) {
            log.error("Web request handling failed on server [{}]: {} {}", server.getName(), request.method(),
                    request.uri(), e);
            if (ctx.channel().isActive()) {
                responseSender.sendInternalServerError(ctx, request, server);
            } else {
                server.requestFinished();
            }
        } finally {
            ReferenceCountUtil.release(request);
        }
    }
}
