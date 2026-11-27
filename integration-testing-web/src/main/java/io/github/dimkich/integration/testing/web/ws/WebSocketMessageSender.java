package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.web.config.WebSocketProperties;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.github.dimkich.integration.testing.web.stream.AbstractChannelMessageSender;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

/**
 * Sends {@link WebSocketMessage} messages into active WebSocket connections.
 */
public class WebSocketMessageSender extends AbstractChannelMessageSender<WebSocketMessage> {
    private static final byte[] EMPTY_BODY = new byte[0];

    public WebSocketMessageSender(ChannelSessionRegistry sessions, WebSerdeResolver serdeResolver,
                                  WebServerManager manager) {
        super(WebSocketMessage.class, sessions, serdeResolver, manager);
    }

    @Override
    protected String transportName() {
        return "WebSocket";
    }

    @Override
    protected byte[] payload(WebServerContext server, WebSocketMessage record) {
        if (record.getPayload() == null) {
            return EMPTY_BODY;
        }
        WebSocketProperties properties = server.getEndpoints().webSocket(record.getUrl());
        StandardSerdeProperties serializer = properties == null ? null : properties.getResponse();
        if (serializer == null) {
            throw new IllegalStateException("No WebSocket serializer configured for " + record.getUrl()
                    + " on server [" + server.getName() + "]");
        }
        return serdeResolver().toBytes(serializer, record.getPayload());
    }

    @Override
    protected ChannelFuture write(Channel channel, WebSocketMessage record, byte[] payload) {
        WebSocketFrameType frameType = record.effectiveFrameType();
        if (frameType == WebSocketFrameType.BINARY) {
            return channel.writeAndFlush(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(payload)));
        }
        return channel.writeAndFlush(new TextWebSocketFrame(Unpooled.wrappedBuffer(payload)));
    }

}
