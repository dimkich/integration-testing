package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.web.dispatch.AbstractStreamRequestHandler;
import io.github.dimkich.integration.testing.web.dispatch.WebExchange;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.DefaultHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;

/**
 * Opens a Server-Sent Events stream for configured SSE endpoints.
 */
public class SseRequestHandler extends AbstractStreamRequestHandler {
    private final ChannelSessionRegistry sessions;

    public SseRequestHandler(WebServerContext server, ChannelSessionRegistry sessions) {
        super(server);
        this.sessions = sessions;
    }

    @Override
    protected boolean supports(WebExchange exchange) {
        return exchange.sseEndpoint() != null && HttpMethod.GET.equals(exchange.method());
    }

    @Override
    protected void open(WebExchange exchange) {
        String path = exchange.path();
        Channel channel = exchange.channel();
        HttpResponse response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK);
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/event-stream; charset=UTF-8");
        response.headers().set(HttpHeaderNames.CACHE_CONTROL, "no-cache");
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE);
        HttpUtil.setTransferEncodingChunked(response, true);

        sessions.register(server.getName(), path, channel);
        channel.closeFuture().addListener(close ->
                sessions.unregister(server.getName(), path, channel));
        channel.writeAndFlush(response).addListener(result -> {
            server.requestFinished();
            if (!result.isSuccess()) {
                channel.close();
            }
        });
    }
}
