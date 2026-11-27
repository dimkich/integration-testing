package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;
import io.github.dimkich.integration.testing.web.dispatch.AbstractStreamRequestHandler;
import io.github.dimkich.integration.testing.web.dispatch.WebExchange;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebDispatcherFactory;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.WebSocketServerHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketServerHandshakerFactory;

/**
 * Performs the WebSocket upgrade handshake for configured WebSocket endpoints.
 */
public class WebSocketUpgradeHandler extends AbstractStreamRequestHandler {
    private static final int MAX_FRAME_LENGTH = 65536;

    private final ChannelSessionRegistry sessions;
    private final WebSerdeResolver serdeResolver;
    private final TestMessages testMessages;
    private final WsDelivery delivery;

    public WebSocketUpgradeHandler(WebServerContext server, ChannelSessionRegistry sessions,
                                   WebSerdeResolver serdeResolver, TestMessages testMessages,
                                   WsDelivery delivery) {
        super(server);
        this.sessions = sessions;
        this.serdeResolver = serdeResolver;
        this.testMessages = testMessages;
        this.delivery = delivery;
    }

    @Override
    protected boolean supports(WebExchange exchange) {
        return exchange.webSocketEndpoint() != null && exchange.isWebSocketUpgrade();
    }

    @Override
    protected void open(WebExchange exchange) {
        String path = exchange.path();
        Channel channel = exchange.channel();
        String sessionHeader = exchange.header(WebDelivery.WS_SESSION_HEADER);
        WsSessionKey sessionKey = sessionHeader == null || sessionHeader.isEmpty()
                ? null : new WsSessionKey(sessionHeader);
        WebSocketServerHandshakerFactory factory = new WebSocketServerHandshakerFactory(
                WebSocketUrls.fromHttpUrl(server.getUrl()) + path, null, true, MAX_FRAME_LENGTH);
        WebSocketServerHandshaker handshaker = factory.newHandshaker(exchange.rawRequest());
        if (handshaker == null) {
            WebSocketServerHandshakerFactory.sendUnsupportedVersionResponse(channel)
                    .addListener(result -> server.requestFinished());
            return;
        }
        handshaker.handshake(channel, exchange.rawRequest()).addListener(result -> {
            if (!result.isSuccess()) {
                server.requestFinished();
                channel.close();
                return;
            }
            sessions.register(server.getName(), path, channel);
            channel.closeFuture().addListener(close -> {
                sessions.unregister(server.getName(), path, channel);
                if (sessionKey != null) {
                    delivery.wsSessionClosed(sessionKey);
                }
            });
            exchange.pipeline().addLast(WebSocketFrameHandler.NAME,
                    new WebSocketFrameHandler(server, path, sessions, serdeResolver, testMessages));
            exchange.pipeline().remove(WebDispatcherFactory.DISPATCHER_HANDLER);
            if (sessionKey != null) {
                delivery.wsEstablished(sessionKey, 0, false);
            }
            server.requestFinished();
        });
    }
}
