package io.github.dimkich.integration.testing.web.embedded;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

/**
 * WebSocket endpoint of the embedded test application. Imported explicitly by the embedded test,
 * so the MOCK test context does not initialize a WebSocket container.
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class MiniWebSocketConfig implements WebSocketConfigurer {
    private final ObjectMapper objectMapper;
    private final MiniWatchWebSocketHandler miniWatchWebSocketHandler = new MiniWatchWebSocketHandler();
    private final MiniThrowingWebSocketHandler miniThrowingWebSocketHandler = new MiniThrowingWebSocketHandler();

    /**
     * Endpoint with real subscription state, exposed as a bean so tests can publish into it.
     *
     * @return watch handler
     */
    @Bean
    MiniWatchWebSocketHandler miniWatchWebSocketHandler() {
        return miniWatchWebSocketHandler;
    }

    /**
     * Endpoint that fails while handling a frame, exposed as a bean so tests can read the attempt
     * count after the handling barrier.
     *
     * @return failing handler
     */
    @Bean
    MiniThrowingWebSocketHandler miniThrowingWebSocketHandler() {
        return miniThrowingWebSocketHandler;
    }

    /**
     * Native WebSocket endpoint that is not wrapped by Spring's instrumentation.
     *
     * @return endpoint bean
     */
    @Bean
    RawEchoEndpoint rawEchoEndpoint() {
        return new RawEchoEndpoint();
    }

    /**
     * Registers native {@code @ServerEndpoint} beans in the embedded servlet container.
     *
     * @return exporter of native WebSocket endpoints
     */
    @Bean
    ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new MiniWebSocketHandler(objectMapper), "/sut/ws")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniWrappingWebSocketHandler(new MiniWebSocketHandler(objectMapper)),
                        "/sut/ws-wrap")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniBinaryWebSocketHandler(objectMapper), "/sut/ws-binary")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniRawWebSocketHandler(), "/sut/ws-text")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniFragmentWebSocketHandler(), "/sut/ws-fragments")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniInvalidWebSocketHandler(), "/sut/ws-invalid")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniPingWebSocketHandler(), "/sut/ws-ping")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniCloseWebSocketHandler(), "/sut/ws-close")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniCloseOnMessageWebSocketHandler(), "/sut/ws-close-on-message")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniRawWebSocketHandler(), "/sut/ws-reject")
                .addInterceptors(new MiniRejectHandshakeInterceptor())
                .setAllowedOrigins("*");
        registry.addHandler(miniWatchWebSocketHandler, "/sut/ws-watch")
                .setAllowedOrigins("*");
        registry.addHandler(miniThrowingWebSocketHandler, "/sut/ws-throw")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniDecoratedSendWebSocketHandler(), "/sut/ws-decorated")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniSilentWebSocketHandler(), "/sut/ws-silent")
                .setAllowedOrigins("*");
        registry.addHandler(new MiniRawWebSocketHandler(), "/sut/ws-slow")
                .addInterceptors(new MiniSlowHandshakeInterceptor())
                .setAllowedOrigins("*");
        registry.addHandler(new MiniReadyWebSocketHandler(), "/sut/ws-ready")
                .setAllowedOrigins("*");
        DefaultHandshakeHandler handshakeHandler = new DefaultHandshakeHandler();
        handshakeHandler.setSupportedProtocols("chat");
        registry.addHandler(new MiniWebSocketHandler(objectMapper), "/sut/ws-protocol")
                .setHandshakeHandler(handshakeHandler)
                .setAllowedOrigins("*");
    }
}
