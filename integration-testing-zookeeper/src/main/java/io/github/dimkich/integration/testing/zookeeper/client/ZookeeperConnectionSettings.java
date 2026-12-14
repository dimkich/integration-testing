package io.github.dimkich.integration.testing.zookeeper.client;

/**
 * Resolved settings of one ZooKeeper connection.
 * <p>
 * The client does not depend on Spring-bound properties: the configuration layer resolves the
 * defaults once and passes an immutable value.
 *
 * @param connectString       full ZooKeeper connect string
 * @param sessionTimeoutMs    session timeout in milliseconds
 * @param connectionTimeoutMs connection timeout in milliseconds
 * @param authScheme          authentication scheme
 * @param auth                authentication data, or {@code null} when authentication is disabled
 * @param batch               batching limits of the connection
 */
public record ZookeeperConnectionSettings(String connectString, int sessionTimeoutMs, int connectionTimeoutMs,
                                          String authScheme, String auth, ZookeeperBatchSettings batch) {

    public ZookeeperConnectionSettings {
        if (batch == null) {
            batch = new ZookeeperBatchSettings();
        }
    }

    /**
     * Creates settings with the module batching defaults.
     *
     * @param connectString       full ZooKeeper connect string
     * @param sessionTimeoutMs    session timeout in milliseconds
     * @param connectionTimeoutMs connection timeout in milliseconds
     * @param authScheme          authentication scheme
     * @param auth                authentication data, or {@code null} when authentication is disabled
     */
    public ZookeeperConnectionSettings(String connectString, int sessionTimeoutMs, int connectionTimeoutMs,
                                       String authScheme, String auth) {
        this(connectString, sessionTimeoutMs, connectionTimeoutMs, authScheme, auth,
                new ZookeeperBatchSettings());
    }
}
