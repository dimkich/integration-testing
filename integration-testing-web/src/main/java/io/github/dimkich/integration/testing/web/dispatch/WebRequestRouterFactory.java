package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebDispatcherFactory;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.sse.SseRequestHandler;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.github.dimkich.integration.testing.web.ws.WebSocketUpgradeHandler;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Composition root of the request handling chain. All transports are assembled here, so the
 * Netty handler depends only on the resulting router and the server lifecycle does not know
 * about concrete handlers. Handlers are stateless, so one router is shared by all connections of
 * a server.
 */
@RequiredArgsConstructor
public class WebRequestRouterFactory implements WebDispatcherFactory {
    private final WebStubRegistry stubRegistry;
    private final WebSerdeResolver serdeResolver;
    private final HttpResponseFactory responseFactory;
    private final HttpResponseSender responseSender;
    private final ChannelSessionRegistry sessions;
    private final TestMessages testMessages;
    private final WsDelivery delivery;
    private final Map<WebServerContext, WebRequestRouter> routers = new ConcurrentHashMap<>();

    /**
     * Creates the Netty entry point for one server.
     *
     * @param server target embedded server
     * @return configured dispatcher
     */
    @Override
    public WebMockDispatcherHandler create(WebServerContext server) {
        return new WebMockDispatcherHandler(server, routers.computeIfAbsent(server, this::createRouter),
                responseSender);
    }

    private WebRequestRouter createRouter(WebServerContext server) {
        WebResponseWriter writer = new WebResponseWriter(serdeResolver, responseFactory, responseSender);
        return new WebRequestRouter(List.of(
                new StubRequestHandler(stubRegistry, writer),
                new WebSocketUpgradeHandler(server, sessions, serdeResolver, testMessages, delivery),
                new SseRequestHandler(server, sessions),
                new NotFoundHandler(responseSender)));
    }
}
