package io.github.dimkich.integration.testing.web.server;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.SslContext;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Assembles the Netty pipeline of one accepted connection: TLS, HTTP codec, request aggregation
 * and the test dispatcher.
 */
final class HttpPipelineInitializer extends ChannelInitializer<SocketChannel> {
    private final WebServerContext server;
    private final SslContext sslContext;
    private final ChannelGroup childChannels;
    private final Supplier<WebDispatcherFactory> dispatcher;
    private final IntSupplier maxContentLength;

    HttpPipelineInitializer(WebServerContext server, SslContext sslContext, ChannelGroup childChannels,
                            Supplier<WebDispatcherFactory> dispatcher, IntSupplier maxContentLength) {
        this.server = server;
        this.sslContext = sslContext;
        this.childChannels = childChannels;
        this.dispatcher = dispatcher;
        this.maxContentLength = maxContentLength;
    }

    @Override
    protected void initChannel(SocketChannel channel) {
        childChannels.add(channel);
        if (sslContext != null) {
            channel.pipeline().addLast("ssl", sslContext.newHandler(channel.alloc()));
        }
        channel.pipeline().addLast("httpCodec", new HttpServerCodec());
        channel.pipeline().addLast("aggregator", new HttpObjectAggregator(maxContentLength.getAsInt()));
        channel.pipeline().addLast(WebDispatcherFactory.DISPATCHER_HANDLER,
                dispatcher.get().create(server));
    }
}
