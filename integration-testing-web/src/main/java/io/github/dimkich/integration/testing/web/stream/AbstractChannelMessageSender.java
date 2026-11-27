package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessageSender;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;

import java.util.Set;

/**
 * Sends streaming messages into active channels of one transport. HTTP-like concerns are
 * reduced to two hooks: {@code payload(WebServerContext, T)} is computed once per message, and
 * {@code write(Channel, T, byte[])} is invoked for every active channel.
 *
 * @param <T> message type handled by the transport
 */
public abstract class AbstractChannelMessageSender<T extends AbstractMessage & StreamingMessage>
        implements TestMessageSender {
    private final Class<T> messageType;
    private final ChannelSessionRegistry sessions;
    private final WebSerdeResolver serdeResolver;
    private final WebServerManager manager;

    protected AbstractChannelMessageSender(Class<T> messageType, ChannelSessionRegistry sessions,
                                           WebSerdeResolver serdeResolver, WebServerManager manager) {
        this.messageType = messageType;
        this.sessions = sessions;
        this.serdeResolver = serdeResolver;
        this.manager = manager;
    }

    @Override
    public boolean canSend(AbstractMessage message) {
        return messageType.isInstance(message)
                && manager.hasServer(connectionOf(messageType.cast(message)));
    }

    @Override
    public Object sendInboundMessage(AbstractMessage message) {
        T record = messageType.cast(message);
        String connection = connectionOf(record);
        String url = urlOf(record);
        WebServerContext server = manager.getServer(connection);
        Set<Channel> channels = sessions.getChannels(connection, url);
        if (channels.isEmpty()) {
            throw new IllegalStateException("No active " + transportName() + " connection for server ["
                    + connection + "] and url [" + url + "]");
        }
        byte[] payload = payload(server, record);
        for (Channel channel : channels) {
            if (!channel.isActive()) {
                continue;
            }
            server.requestStarted();
            write(channel, record, payload)
                    .addListener(future -> server.requestFinished());
        }
        return null;
    }

    /**
     * Returns the transport name used in diagnostics, for example {@code WebSocket}.
     */
    protected abstract String transportName();

    protected String connectionOf(T record) {
        return record.getConnection();
    }

    protected String urlOf(T record) {
        return record.getUrl();
    }

    /**
     * Serializes the message into transport payload bytes. Called once per message.
     */
    protected abstract byte[] payload(WebServerContext server, T record);

    /**
     * Writes the prepared payload into one channel.
     */
    protected abstract ChannelFuture write(Channel channel, T record, byte[] payload);

    protected final WebSerdeResolver serdeResolver() {
        return serdeResolver;
    }
}
