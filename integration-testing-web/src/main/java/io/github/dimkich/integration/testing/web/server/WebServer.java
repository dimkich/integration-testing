package io.github.dimkich.integration.testing.web.server;

import io.netty.channel.EventLoopGroup;

/**
 * Embedded web server managed by {@link WebServerManager}.
 * <p>
 * The manager depends on this lifecycle contract rather than on the Netty implementation, and the
 * request handlers use the {@link WebServerContext} view of the same server.
 */
public interface WebServer extends WebServerContext {

    /**
     * Starts the server if it has not been started yet.
     *
     * @param bossGroup   shared acceptor group owned by the server manager
     * @param workerGroup shared worker group owned by the server manager
     */
    void start(EventLoopGroup bossGroup, EventLoopGroup workerGroup);

    /**
     * Stops the server gracefully. Shared event loop groups are owned by the server manager.
     */
    void stop();

    /**
     * Returns the actual listening port, or the configured port before the server is started.
     *
     * @return listening port
     */
    int getActualPort();

    /**
     * Returns the actual server URL.
     *
     * @return URL in the form {@code http(s)://host:port}
     */
    String getUrl();
}
