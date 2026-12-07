package io.github.dimkich.integration.testing.redis.config.container;

import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.redis.config.RedisConnectionBaseProperties;
import io.github.dimkich.integration.testing.redis.config.RedisProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Redis adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the Redis startup settings, publishes the endpoint and keeps the external endpoint
 * untouched: its global parts may be configured in {@code application.yml}, which is not visible
 * during the bootstrap phase, so they are validated later by
 * {@link io.github.dimkich.integration.testing.redis.config.RedisProperties}.
 */
class RedisContainerProvider extends AbstractNamedContainerProvider<RedisConnectionBaseProperties,
        RedisContainerProperties> {

    RedisContainerProvider() {
        super("Redis", RedisProperties.CONNECTIONS_PREFIX, RedisConnectionBaseProperties.class,
                RedisConnectionBaseProperties::new);
    }

    @Override
    public boolean isContainerized(RedisConnectionBaseProperties connection) {
        return connection.isContainerized();
    }

    /**
     * Binds a connection from the connection map.
     * <p>
     * The default helper binds a connection by its property name, which Spring Boot accepts only
     * in canonical kebab-case form. Redis connection names are logical bean-name prefixes and are
     * commonly camelCase ({@code redissonConnectionFactory}), so the whole map is bound here and
     * the entry is looked up by its original name.
     */
    @Override
    public RedisConnectionBaseProperties bindConnection(ConfigurableEnvironment environment, String name) {
        Map<String, RedisConnectionBaseProperties> connections = Binder.get(environment)
                .bind(getPrefix(), Bindable.mapOf(String.class, getConnectionType())
                        .withBindRestrictions(Bindable.BindRestriction.NO_DIRECT_PROPERTY))
                .orElseGet(Map::of);
        return connections.getOrDefault(name, getConnectionFactory().get());
    }

    @Override
    protected RedisContainerProperties getContainerProperties(RedisConnectionBaseProperties connection) {
        return connection.getContainer() == null ? new RedisContainerProperties() : connection.getContainer();
    }

    @Override
    protected void configureContainer(GenericContainer<?> container, RedisConnectionBaseProperties connection,
                                      RedisContainerProperties properties) {
        container.withExposedPorts(properties.resolvePort());
        applyPassword(container, properties);
        container.waitingFor(Wait.forLogMessage(properties.resolveWaitLogMessage(),
                properties.resolveWaitLogTimes()));
    }

    @Override
    protected Map<String, Object> endpointProperties(String name, RedisConnectionBaseProperties connection,
                                                     GenericContainer<?> container) {
        RedisContainerProperties properties = getContainerProperties(connection);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("host", container.getHost());
        values.put("port", container.getMappedPort(properties.resolvePort()));
        values.put("user", "");
        values.put("password", properties.resolvePassword());
        values.put("container.enabled", true);
        return values;
    }

    private void applyPassword(GenericContainer<?> container, RedisContainerProperties properties) {
        if (!properties.hasPassword() || hasCommand(properties)) {
            return;
        }
        container.withCommand("redis-server", "--requirepass", properties.getPassword());
    }

    private boolean hasCommand(RedisContainerProperties properties) {
        return properties.getCommand() != null && properties.getCommand().length > 0;
    }
}
