package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperConnectionSettings;
import io.github.dimkich.integration.testing.zookeeper.config.container.ZookeeperContainerProperties;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * Connection settings available before the application context is refreshed: endpoint, timeouts,
 * authentication and the container block.
 * <p>
 * The serde settings and the managed root are bound later by {@link ZookeeperConnectionProperties},
 * when the core string-to-type converter is available.
 */
@Data
public class ZookeeperConnectionBaseProperties {

    /** Full ZooKeeper connect string, for example {@code host1:2181,host2:2181/app}. */
    private String connectString;

    /** ZooKeeper host used when {@link #connectString} is not set. */
    private String host;

    /** ZooKeeper client port used with {@link #host}. */
    private Integer port;

    /** Authentication scheme added to the framework session; {@code digest} by default. */
    private String authScheme;

    /** Authentication data in the form {@code user:password}; disabled when blank. */
    private String auth;

    /** Session timeout in milliseconds. */
    private Integer sessionTimeoutMs;

    /**
     * Connection timeout in milliseconds. The value is also used as the ZooKeeper request deadline
     * and as the barrier wait deadline.
     */
    private Integer connectionTimeoutMs;

    /**
     * Whether the framework tracks subtree changes with a persistent recursive watch and skips
     * unnecessary full reads. Enabled by default; disable it when the SUT must not see the
     * technical framework znode or when the environment forbids creating it.
     */
    private Boolean watchChanges;

    /** Batching limits of this connection; unset values inherit the module defaults. */
    private ZookeeperBatchProperties batch = new ZookeeperBatchProperties();

    /** Container of this connection; {@code null} means the default ZooKeeper preset. */
    private ZookeeperContainerProperties container;

    /**
     * Returns whether the connection uses an embedded container.
     * <p>
     * A {@code container} block decides on its own: it is active unless {@code enabled=false}.
     * Without the block, the connection is containerized unless an external connect string or
     * host is configured.
     *
     * @return {@code true} when the connection uses a container
     */
    public boolean isContainerized() {
        if (container != null) {
            return container.isEnabled();
        }
        return !StringUtils.hasText(connectString) && !StringUtils.hasText(host);
    }

    /**
     * Resolves the connect string of the framework session.
     *
     * @return connect string
     * @throws IllegalStateException when neither a connect string nor a host is configured
     */
    public String resolveConnectString() {
        if (StringUtils.hasText(connectString)) {
            return connectString;
        }
        if (StringUtils.hasText(host)) {
            return host + ":" + resolvePort();
        }
        throw new IllegalStateException("ZooKeeper connect string is not configured: set "
                + "connect-string or host, or declare a container");
    }

    /**
     * Returns the client port: the configured value wins over the default.
     *
     * @return client port
     */
    public int resolvePort() {
        return port == null || port <= 0 ? 2181 : port;
    }

    /**
     * Returns the session timeout: a non-positive value means the default.
     *
     * @return session timeout in milliseconds
     */
    public int resolveSessionTimeoutMs() {
        return sessionTimeoutMs == null || sessionTimeoutMs <= 0
                ? 30000 : sessionTimeoutMs;
    }

    /**
     * Returns the connection timeout: a non-positive value means the default.
     *
     * @return connection timeout in milliseconds
     */
    public int resolveConnectionTimeoutMs() {
        return connectionTimeoutMs == null || connectionTimeoutMs <= 0
                ? 10000 : connectionTimeoutMs;
    }

    /**
     * Returns whether the change tracker is enabled. The value is inherited from the module
     * defaults when the connection does not set it.
     *
     * @return {@code true} when change tracking is enabled
     */
    public boolean resolveWatchChanges() {
        return watchChanges == null || watchChanges;
    }

    /**
     * Applies the endpoint defaults of the module to a connection that does not define its own
     * endpoint. The pre-Spring container probe sees only the connection block, so the global
     * {@code connect-string}/{@code host}/{@code port} must be copied before the container
     * decision is made.
     *
     * @param defaults module-level connection defaults
     */
    public void applyEndpointDefaults(ZookeeperConnectionBaseProperties defaults) {
        if (defaults == null) {
            return;
        }
        if (!StringUtils.hasText(connectString) && !StringUtils.hasText(host)) {
            connectString = defaults.connectString;
            host = defaults.host;
        }
        if (port == null) {
            port = defaults.port;
        }
    }

    /**
     * Returns the authentication scheme, {@code digest} by default.
     *
     * @return authentication scheme
     */
    public String resolveAuthScheme() {
        return StringUtils.hasText(authScheme) ? authScheme : "digest";
    }

    /**
     * Returns the authentication data, or {@code null} when authentication is disabled.
     *
     * @return authentication data in the form {@code user:password}, or {@code null}
     */
    public String resolveAuth() {
        return StringUtils.hasText(auth) ? auth : null;
    }

    /**
     * Resolves the client settings once, with all defaults applied.
     *
     * @return immutable client settings
     * @throws IllegalStateException when neither a connect string nor a host is configured
     */
    public ZookeeperConnectionSettings resolveClientSettings() {
        return new ZookeeperConnectionSettings(resolveConnectString(), resolveSessionTimeoutMs(),
                resolveConnectionTimeoutMs(), resolveAuthScheme(), resolveAuth(),
                resolveBatchSettings());
    }

    /**
     * Resolves the batching limits with all defaults applied.
     *
     * @return immutable batching settings
     */
    public ZookeeperBatchSettings resolveBatchSettings() {
        ZookeeperBatchProperties resolved = batch == null ? new ZookeeperBatchProperties() : batch;
        return new ZookeeperBatchSettings(valueOrZero(resolved.getReadLevelPaths()),
                valueOrZero(resolved.getReadPaths()),
                valueOrZero(resolved.getWriteOperations()),
                valueOrZero(resolved.getWriteBytes()));
    }

    private int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    /**
     * Returns the container settings of the connection; a missing block means the module
     * defaults.
     *
     * @return container settings, never {@code null}
     */
    public ZookeeperContainerProperties resolveContainer() {
        return container == null ? new ZookeeperContainerProperties() : container;
    }

    /**
     * Validates that an external connection has an endpoint.
     *
     * @param name connection name used in the error message
     */
    public void validateExternal(String name) {
        if (!StringUtils.hasText(connectString) && !StringUtils.hasText(host)) {
            throw new IllegalStateException("ZooKeeper connection '" + name + "' has no endpoint: set "
                    + "integration.testing.zookeeper.connections." + name
                    + ".connect-string or .host, or declare a container");
        }
    }
}
