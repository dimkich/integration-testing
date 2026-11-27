package io.github.dimkich.integration.testing.web.server;

import io.github.dimkich.integration.testing.web.config.WebBootstrapProperties;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.config.WebEndpointIndex;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.util.concurrent.GlobalEventExecutor;
import lombok.Getter;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Embedded Netty HTTP server. The server starts before ordinary Spring singletons are
 * instantiated, so the actual port can be published in the environment before the system under
 * test resolves its placeholders.
 */
@Slf4j
class NettyWebServer implements WebServer {
    /**
     * Server name, unique within the Spring context.
     */
    @Getter(onMethod_ = @Override)
    private final String name;
    /**
     * Host the server is bound to.
     */
    private final String host;
    private final int configuredPort;
    /**
     * Whether the server uses TLS.
     */
    @Getter
    private final boolean ssl;
    private final Supplier<WebDispatcherFactory> dispatch;
    private final ServerConfiguration configuration;
    /**
     * Runtime counters of the server.
     */
    private final WebServerRuntime runtime = new WebServerRuntime();
    private final ChannelGroup childChannels = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

    private volatile int actualPort = -1;
    private volatile Channel serverChannel;

    NettyWebServer(String name, WebBootstrapProperties bootstrap,
                   Supplier<WebDispatcherFactory> dispatch, Supplier<WebConfiguration> configuration) {
        this.name = name;
        this.host = bootstrap.effectiveHost();
        this.configuredPort = bootstrap.effectivePort();
        this.ssl = bootstrap.effectiveSsl();
        this.dispatch = dispatch;
        this.configuration = new ServerConfiguration(name, configuration);
    }

    /**
     * Starts the server if it has not been started yet.
     *
     * @param bossGroup   shared acceptor group owned by the server manager
     * @param workerGroup shared worker group owned by the server manager
     */
    @SneakyThrows
    @Override
    public synchronized void start(EventLoopGroup bossGroup, EventLoopGroup workerGroup) {
        if (serverChannel != null) {
            return;
        }
        SslContext sslContext = ssl ? SelfSignedSslContextFactory.create(host) : null;
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childHandler(new HttpPipelineInitializer(this, sslContext, childChannels, dispatch,
                        configuration::maxContentLength));

        serverChannel = bootstrap.bind(host, configuredPort).sync().channel();
        actualPort = ((InetSocketAddress) serverChannel.localAddress()).getPort();
        log.info("Web server [{}] started on {}", name, getUrl());
    }

    /**
     * Stops the server gracefully. Shared event loop groups are owned by the server manager and
     * are shut down after all servers have stopped.
     */
    @Override
    public synchronized void stop() {
        if (serverChannel == null) {
            return;
        }
        log.debug("Stopping web server [{}] on {}", name, getUrl());
        serverChannel.close().syncUninterruptibly();
        serverChannel = null;
        childChannels.close().awaitUninterruptibly(5, TimeUnit.SECONDS);
        actualPort = -1;
    }

    /**
     * Returns the actual listening port, or the configured port before the server is started.
     *
     * @return listening port
     */
    @Override
    public int getActualPort() {
        return actualPort < 0 ? configuredPort : actualPort;
    }

    /**
     * Returns the actual server URL.
     *
     * @return URL in the form {@code http(s)://host:port}
     */
    @Override
    public String getUrl() {
        return url(ssl ? "https" : "http");
    }

    /**
     * Returns the endpoint configuration of this server. The index is built lazily because
     * servers start before ordinary Spring singletons and therefore before {@code WebProperties}
     * is bound.
     *
     * @return immutable endpoint index
     */
    @Override
    public WebEndpointIndex getEndpoints() {
        return configuration.endpoints();
    }

    @Override
    public void requestStarted() {
        runtime.requestStarted();
    }

    @Override
    public void requestFinished() {
        runtime.requestFinished();
    }

    private String url(String scheme) {
        return scheme + "://" + host + ":" + getActualPort();
    }
}
