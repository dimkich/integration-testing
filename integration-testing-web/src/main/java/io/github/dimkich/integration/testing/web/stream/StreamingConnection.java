package io.github.dimkich.integration.testing.web.stream;

/**
 * Open connection of the test client to a streaming endpoint of the system under test.
 * <p>
 * The contract is shared by SSE subscriptions and WebSocket connections, so their registries have
 * one lifecycle implementation. Every connection belongs to one test HTTP client and publishes
 * received messages into the test message queue.
 */
public interface StreamingConnection extends AutoCloseable {

    /**
     * Returns {@code true} while the connection is open and can receive messages.
     *
     * @return {@code true} when the connection is open
     */
    boolean isOpen();

    /**
     * Returns the name of the test HTTP client that owns the connection.
     *
     * @return client bean name
     */
    String getClientName();

    /**
     * Closes the connection. Repeated calls are allowed and have no effect.
     */
    @Override
    void close();
}
