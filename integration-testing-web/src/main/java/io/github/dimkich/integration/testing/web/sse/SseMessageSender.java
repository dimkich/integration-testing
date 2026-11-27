package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.web.config.SseProperties;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.github.dimkich.integration.testing.web.stream.AbstractChannelMessageSender;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.handler.codec.http.DefaultHttpContent;

import java.nio.charset.StandardCharsets;

/**
 * Sends {@link Sse} events into active SSE connections.
 */
public class SseMessageSender extends AbstractChannelMessageSender<Sse> {
    private final SseWriter writer;

    public SseMessageSender(ChannelSessionRegistry sessions, WebSerdeResolver serdeResolver, WebServerManager manager,
                            SseWriter writer) {
        super(Sse.class, sessions, serdeResolver, manager);
        this.writer = writer;
    }

    @Override
    protected String transportName() {
        return "SSE";
    }

    @Override
    protected byte[] payload(WebServerContext server, Sse record) {
        String data = serialize(server, record);
        String chunk = writer.format(record.getId(), record.getEvent(), data, record.getComment());
        return chunk.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected ChannelFuture write(Channel channel, Sse record, byte[] payload) {
        return channel.writeAndFlush(new DefaultHttpContent(Unpooled.wrappedBuffer(payload)));
    }

    private String serialize(WebServerContext server, Sse record) {
        if (record.getData() == null) {
            return null;
        }
        SseProperties properties = server.getEndpoints().sse(record.getUrl());
        if (properties == null || properties.getResponse() == null) {
            throw new IllegalStateException("No SSE serializer configured for " + record.getUrl()
                    + " on server [" + server.getName() + "]");
        }
        return serdeResolver().toText(properties.getResponse(), record.getData());
    }
}
