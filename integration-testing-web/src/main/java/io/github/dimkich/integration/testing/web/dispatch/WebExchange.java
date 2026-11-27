package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.config.HttpEndpoint;
import io.github.dimkich.integration.testing.web.config.SseProperties;
import io.github.dimkich.integration.testing.web.config.WebSocketProperties;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.QueryStringDecoder;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One incoming HTTP request together with its routing context. The URI is decoded once and shared
 * by matching and response encoding.
 * <p>
 * Handlers use the intent methods of this class instead of reaching into the Netty request and
 * channel. Raw Netty objects are available only at the protocol boundary, for example when a
 * WebSocket handshake needs the original request.
 */
public final class WebExchange {
    private final WebServerContext server;
    private final ChannelHandlerContext ctx;
    private final FullHttpRequest request;
    private final QueryStringDecoder uri;
    private final ByteBuffer body;

    private HttpEndpoint endpoint;
    private boolean endpointResolved;

    /**
     * Creates the exchange.
     *
     * @param server  target embedded server
     * @param ctx     channel context
     * @param request incoming request
     * @param uri     decoded request URI and query parameters
     * @param body    request body as a read-only buffer
     */
    public WebExchange(WebServerContext server, ChannelHandlerContext ctx, FullHttpRequest request,
                       QueryStringDecoder uri, ByteBuffer body) {
        this.server = server;
        this.ctx = ctx;
        this.request = request;
        this.uri = uri;
        this.body = body;
    }

    /**
     * Returns the decoded request path.
     *
     * @return request path
     */
    public String path() {
        return uri.path();
    }

    /**
     * Returns the name of the target server.
     *
     * @return server name
     */
    public String serverName() {
        return server.getName();
    }

    /**
     * Returns the request method.
     *
     * @return request method
     */
    public HttpMethod method() {
        return request.method();
    }

    /**
     * Returns the request method name.
     *
     * @return request method name
     */
    public String methodName() {
        return method().name();
    }

    /**
     * Returns the first value of a request header.
     *
     * @param name header name
     * @return header value, or {@code null} when the header is absent
     */
    public String header(CharSequence name) {
        return request.headers().get(name);
    }

    /**
     * Returns all request headers.
     *
     * @return request headers
     */
    public HttpHeaders requestHeaders() {
        return request.headers();
    }

    /**
     * Returns the decoded query parameters.
     *
     * @return query parameters by name
     */
    public Map<String, List<String>> queryParameters() {
        return uri.parameters();
    }

    /**
     * Returns the request body as a read-only buffer.
     *
     * @return request body
     */
    ByteBuffer body() {
        return body;
    }

    /**
     * Returns the request body as text.
     *
     * @return request body decoded as UTF-8
     */
    public String requestBodyText() {
        return request.content().toString(StandardCharsets.UTF_8);
    }

    /**
     * Returns the configured HTTP endpoint of the request.
     * <p>
     * The endpoint is resolved once per exchange and reused by routing, matching and response
     * encoding.
     *
     * @return endpoint configuration, or empty when the endpoint is not declared
     */
    public Optional<HttpEndpoint> httpEndpoint() {
        return Optional.ofNullable(endpoint());
    }

    /**
     * Returns the configured HTTP endpoint of the request, resolved once per exchange.
     *
     * @return endpoint configuration, or {@code null} when the endpoint is not declared
     */
    HttpEndpoint endpoint() {
        if (!endpointResolved) {
            endpoint = server.getEndpoints().http(path(), methodName()).orElse(null);
            endpointResolved = true;
        }
        return endpoint;
    }

    /**
     * Returns the configured WebSocket endpoint of the request.
     *
     * @return endpoint configuration, or {@code null} when the endpoint is not declared
     */
    public WebSocketProperties webSocketEndpoint() {
        return server.getEndpoints().webSocket(path());
    }

    /**
     * Returns the configured SSE endpoint of the request.
     *
     * @return endpoint configuration, or {@code null} when the endpoint is not declared
     */
    public SseProperties sseEndpoint() {
        return server.getEndpoints().sse(path());
    }

    /**
     * Checks whether the request asks for a WebSocket upgrade.
     *
     * @return {@code true} when the {@code Upgrade} header requests WebSocket
     */
    public boolean isWebSocketUpgrade() {
        String upgrade = header(HttpHeaderNames.UPGRADE);
        return upgrade != null && HttpHeaderValues.WEBSOCKET.contentEqualsIgnoreCase(upgrade);
    }

    /**
     * Returns whether the connection should stay open after the response.
     *
     * @return {@code true} when the request asks for keep-alive
     */
    public boolean keepAlive() {
        return HttpUtil.isKeepAlive(request);
    }

    /**
     * Returns the channel of the request.
     *
     * @return Netty channel
     */
    public Channel channel() {
        return ctx.channel();
    }

    /**
     * Returns the pipeline of the request channel.
     *
     * @return Netty pipeline
     */
    public ChannelPipeline pipeline() {
        return channel().pipeline();
    }

    /**
     * Closes the connection and marks the request lifecycle as finished.
     */
    public void close() {
        channel().close().addListener(result -> requestFinished());
    }

    /**
     * Resets the connection without a graceful close and marks the request lifecycle as finished.
     */
    public void resetConnection() {
        channel().config().setOption(ChannelOption.SO_LINGER, 0);
        close();
    }

    /**
     * Returns the raw Netty request for protocol adapters such as a WebSocket handshake.
     * <p>
     * Handlers must prefer the intent methods of this class. This accessor is intended only for
     * code that passes the original request to a protocol library.
     *
     * @return raw incoming request
     */
    public FullHttpRequest rawRequest() {
        return request;
    }

    /**
     * Marks the end of the tracked request lifecycle.
     */
    public void requestFinished() {
        server.requestFinished();
    }

    WebServerContext server() {
        return server;
    }

    ChannelHandlerContext ctx() {
        return ctx;
    }
}
