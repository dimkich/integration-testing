package io.github.dimkich.integration.testing.web.server;

import io.github.dimkich.integration.testing.web.config.WebEndpointIndex;

/**
 * Runtime view of one embedded server needed by request handlers and message senders.
 * Handlers depend on this interface rather than on the Netty implementation, so the dispatch
 * package does not need to know how the server is started.
 */
public interface WebServerContext {
    /**
     * Returns the server name used in test declarations and messages.
     *
     * @return server name
     */
    String getName();

    /**
     * Returns the endpoint configuration of the server.
     *
     * @return immutable endpoint index
     */
    WebEndpointIndex getEndpoints();

    /**
     * Returns the actual server URL.
     *
     * @return URL in the form {@code http(s)://host:port}
     */
    String getUrl();

    /**
     * Marks the beginning of an operation tracked by wait-completion.
     */
    void requestStarted();

    /**
     * Marks the completion of an operation tracked by wait-completion.
     */
    void requestFinished();
}
