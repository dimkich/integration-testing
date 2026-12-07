package io.github.dimkich.integration.testing.postgresql.config;

import io.github.dimkich.integration.testing.postgresql.config.container.PostgresContainerProperties;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * Connection settings available before the application context is refreshed: endpoint, credentials
 * and the optional container.
 * <p>
 * The container block decides on its own: it is active unless {@code enabled=false}. Without the
 * block, the connection is containerized unless an external {@code host} is configured. The
 * storage settings are bound later by {@link PostgresProperties.Connection}, when the core
 * property-merge machinery is available.
 */
@Data
public class PostgresConnectionBaseProperties {

    /** PostgreSQL host. */
    private String host;

    /** PostgreSQL port. */
    private Integer port;

    /** Database name. */
    private String database;

    /** PostgreSQL user. */
    private String user;

    /** PostgreSQL password. */
    private String password;

    /** Container of this connection; {@code null} means the default container. */
    private PostgresContainerProperties container;

    /**
     * Returns whether the connection uses an embedded container.
     * <p>
     * A {@code container} block decides on its own: it is active unless {@code enabled=false}.
     * Without the block, the connection is containerized unless an external {@code host} is
     * configured.
     *
     * @return {@code true} when the connection uses a container
     */
    public boolean isContainerized() {
        if (container != null) {
            return container.isEnabled();
        }
        return !StringUtils.hasText(host);
    }

    /**
     * Validates that an external connection has a host.
     *
     * @param name connection name used in error messages
     * @throws IllegalStateException when the host is missing
     */
    public void validateExternal(String name) {
        if (!StringUtils.hasText(host)) {
            throw new IllegalStateException("PostgreSQL connection '" + name + "' has no host: set "
                    + PostgresProperties.CONNECTIONS_PREFIX + "." + name
                    + ".host or declare a container");
        }
    }
}
