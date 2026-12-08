package io.github.dimkich.integration.testing.redis.config.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.redis.config.RedisConnectionBaseProperties;
import io.github.dimkich.integration.testing.redis.config.RedisProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Redis adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the Redis startup settings, publishes the endpoint and keeps the external endpoint
 * untouched: its global parts are validated later by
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

    @Override
    public Set<String> getSpecificationProperties() {
        return Set.of("container", "host");
    }

    /**
     * Binds only the requested connection.
     * <p>
     * The whole map must not be bound here: another connection may reference an endpoint that is
     * published by a container started later, and the failed entry would prevent the whole map
     * from binding.
     */
    @Override
    public RedisConnectionBaseProperties bindConnection(ConfigurableEnvironment environment, String name) {
        if (ConnectionNames.hasDescendants(environment, getPrefix(), name)) {
            return Binder.get(environment)
                    .bind(getPrefix() + "." + ConnectionNames.canonical(name), getConnectionType())
                    .orElseGet(getConnectionFactory());
        }
        return getConnectionFactory().get();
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
