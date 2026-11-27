package io.github.dimkich.integration.testing.web.server;

import io.netty.channel.ChannelHandler;

/**
 * Creates the Netty entry point of a server. The server lifecycle depends on this interface,
 * and the dispatch package provides the implementation, so the server package does not import
 * concrete request handlers.
 */
public interface WebDispatcherFactory {
    /**
     * Name of the dispatcher handler in the Netty pipeline.
     */
    String DISPATCHER_HANDLER = "dispatcher";

    /**
     * Creates a dispatcher for one server.
     *
     * @param server target server
     * @return Netty channel handler
     */
    ChannelHandler create(WebServerContext server);
}
