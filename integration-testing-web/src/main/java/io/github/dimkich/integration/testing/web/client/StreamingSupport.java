package io.github.dimkich.integration.testing.web.client;

import lombok.experimental.UtilityClass;

/**
 * Common checks and helpers of streaming connection registries.
 */
@UtilityClass
public final class StreamingSupport {
    /**
     * Diagnostic of a streaming request in an environment without a real server.
     */
    public static final String EMBEDDED_REQUIRED_MESSAGE = "SSE and WebSocket connections require an "
            + "embedded servlet web environment (RANDOM_PORT or DEFINED_PORT); the MOCK environment cannot stream";

    /**
     * Returns the connection name used in diagnostics and in the test message queue.
     *
     * @param connection declared connection name, may be {@code null} or empty
     * @return default connection name when the declaration does not specify one
     */
    public static String connectionName(String connection) {
        return connection == null || connection.isEmpty() ? "default" : connection;
    }

    /**
     * Checks that the test declares at least one HTTP client.
     *
     * @param clients clients declared by the test
     * @throws IllegalStateException when streaming is requested without a declared client
     */
    public static void requireEnabled(TestHttpClients clients) {
        if (clients.isEmpty()) {
            throw new IllegalStateException("Test HTTP client is not enabled; declare "
                    + "@EnableTestWeb(httpClients = @EnableTestWeb.HttpClient)");
        }
    }

    /**
     * Checks that the application runs in an embedded servlet environment.
     *
     * @param clients clients declared by the test
     * @throws IllegalStateException when streaming is requested in the MOCK environment
     */
    public static void requireEmbedded(TestHttpClients clients) {
        if (!clients.isEmbedded()) {
            throw new IllegalStateException(EMBEDDED_REQUIRED_MESSAGE);
        }
    }

    /**
     * Checks that two connections with one name use the same client.
     *
     * @param connection     connection name
     * @param previousClient client of the existing connection
     * @param client         client of the new connection
     * @param transport      transport name used in the error message
     * @throws IllegalStateException when the clients differ
     */
    public static void requireSameClient(String connection, String previousClient, String client,
                                         String transport) {
        if (!previousClient.equals(client)) {
            throw new IllegalStateException(transport + " connection [" + connection
                    + "] is already used by client [" + previousClient + "]");
        }
    }
}
