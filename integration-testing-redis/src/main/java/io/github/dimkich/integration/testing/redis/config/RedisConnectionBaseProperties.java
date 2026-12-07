package io.github.dimkich.integration.testing.redis.config;

import io.github.dimkich.integration.testing.redis.config.container.RedisContainerProperties;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * Connection settings available before the application context is refreshed: endpoint, credentials
 * and the optional container.
 * <p>
 * The container block decides on its own: it is active unless {@code enabled=false}. Without the
 * block, the connection is containerized unless an external {@code host} is configured. The serde
 * settings are bound later by {@link RedisProperties.Connection}, when the core
 * {@code String -> Type} converter is available.
 */
@Data
public class RedisConnectionBaseProperties {

    /** Redis host. */
    private String host;

    /** Redis port. */
    private Integer port;

    /** Redis username; {@code root} and blank values are normalized to {@code null}. */
    private String user;

    /** Redis password. */
    private String password;

    /** Container of this connection; {@code null} means the default container. */
    private RedisContainerProperties container;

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
}
