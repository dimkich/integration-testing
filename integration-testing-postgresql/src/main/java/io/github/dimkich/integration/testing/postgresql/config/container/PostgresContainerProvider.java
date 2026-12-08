package io.github.dimkich.integration.testing.postgresql.config.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.postgresql.config.PostgresConnectionBaseProperties;
import io.github.dimkich.integration.testing.postgresql.config.PostgresProperties;
import org.springframework.boot.context.properties.bind.AbstractBindHandler;
import org.springframework.boot.context.properties.bind.BindContext;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * PostgreSQL adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the database credentials, publishes the endpoint and keeps the external endpoint
 * untouched: its global parts are validated later by {@link PostgresProperties}.
 */
class PostgresContainerProvider extends AbstractNamedContainerProvider<PostgresConnectionBaseProperties,
        PostgresContainerProperties> {

    private static final String INIT_SCRIPT_TARGET =
            "/docker-entrypoint-initdb.d/00-integration-testing.sql";

    private static final BindHandler CONNECTION_BIND_HANDLER = new ConnectionBindHandler();

    PostgresContainerProvider() {
        super("PostgreSQL", PostgresProperties.CONNECTIONS_PREFIX, PostgresConnectionBaseProperties.class,
                PostgresConnectionBaseProperties::new);
    }

    @Override
    public boolean isContainerized(PostgresConnectionBaseProperties connection) {
        return connection.isContainerized();
    }

    @Override
    public Set<String> getSpecificationProperties() {
        return Set.of("container", "host", "database", "user", "password");
    }

    /**
     * Binds only the requested connection.
     * <p>
     * The whole map must not be bound here: another connection may reference an endpoint that is
     * published by a container started later, and the failed entry would prevent the whole map
     * from binding.
     */
    @Override
    public PostgresConnectionBaseProperties bindConnection(ConfigurableEnvironment environment, String name) {
        if (ConnectionNames.hasDescendants(environment, getPrefix(), name)) {
            return Binder.get(environment)
                    .bind(getPrefix() + "." + ConnectionNames.canonical(name),
                            Bindable.of(getConnectionType()), CONNECTION_BIND_HANDLER)
                    .orElseGet(getConnectionFactory());
        }
        return getConnectionFactory().get();
    }

    @Override
    protected PostgresContainerProperties getContainerProperties(PostgresConnectionBaseProperties connection) {
        return connection.getContainer() == null ? new PostgresContainerProperties() : connection.getContainer();
    }

    @Override
    protected void configureContainer(GenericContainer<?> container, PostgresConnectionBaseProperties connection,
                                      PostgresContainerProperties properties) {
        container.withExposedPorts(properties.resolvePort());
        container.withEnv("POSTGRES_USER", properties.resolveUser());
        container.withEnv("POSTGRES_PASSWORD", properties.resolvePassword());
        container.withEnv("POSTGRES_DB", properties.resolveDatabase());
        applyCommand(container, properties);
        applyInitScript(container, properties);
        container.waitingFor(Wait.forLogMessage(properties.resolveWaitLogMessage(),
                properties.resolveWaitLogTimes()));
    }

    @Override
    protected Map<String, Object> endpointProperties(String name, PostgresConnectionBaseProperties connection,
                                                     GenericContainer<?> container) {
        PostgresContainerProperties properties = getContainerProperties(connection);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("host", container.getHost());
        values.put("port", container.getMappedPort(properties.resolvePort()));
        values.put("database", properties.resolveDatabase());
        values.put("user", properties.resolveUser());
        values.put("password", properties.resolvePassword());
        values.put("container.enabled", true);
        return values;
    }

    @Override
    public void initializeExternal(String name, PostgresConnectionBaseProperties connection) {
        connection.validateExternal(name);
    }

    private void applyCommand(GenericContainer<?> container, PostgresContainerProperties properties) {
        if (properties.getCommand() != null && properties.getCommand().length > 0) {
            return;
        }
        container.withCommand("postgres", "-c", "fsync=off");
    }

    private void applyInitScript(GenericContainer<?> container, PostgresContainerProperties properties) {
        if (!properties.hasInitScript()) {
            return;
        }
        try {
            container.withCopyFileToContainer(
                    MountableFile.forClasspathResource(properties.getInitScriptPath()),
                    INIT_SCRIPT_TARGET);
        } catch (RuntimeException e) {
            throw new IllegalStateException("PostgreSQL container init script '"
                    + properties.getInitScriptPath() + "' is not available on the classpath", e);
        }
    }

    /**
     * Forbids a direct property for a connection entry so an empty YAML declaration is bound from
     * the properties published by the container instead of being converted from an empty string.
     * The same rule is applied to the main-context binding by
     * {@code PostgresConnectionBindHandlerAdvisor}.
     */
    private static final class ConnectionBindHandler extends AbstractBindHandler {

        @Override
        public <T> Bindable<T> onStart(ConfigurationPropertyName name, Bindable<T> target, BindContext context) {
            Bindable<T> resolved = super.onStart(name, target, context);
            if (resolved == null || !PostgresConnectionBaseProperties.class.isAssignableFrom(
                    resolved.getType().resolve(Object.class))) {
                return resolved;
            }
            return resolved.withBindRestrictions(Bindable.BindRestriction.NO_DIRECT_PROPERTY);
        }
    }
}
