package io.github.dimkich.integration.testing.container;

import com.playtika.testcontainer.common.properties.CommonContainerProperties;
import com.playtika.testcontainer.common.utils.ContainerUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.testcontainers.containers.GenericContainer;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Standard Playtika implementation of {@link NamedContainerProvider}.
 * <p>
 * The core class owns the container lifecycle: it creates a {@link GenericContainer}, applies the
 * common Playtika settings, starts it and stops it when the module fails after the start. A module
 * describes only its container: the common properties type, environment, command, readiness check
 * and the endpoint properties to publish.
 *
 * @param <C> connection properties bound during the bootstrap phase
 * @param <P> container properties of the module
 */
@Slf4j
@RequiredArgsConstructor
public abstract class AbstractNamedContainerProvider<C, P extends CommonContainerProperties>
        implements NamedContainerProvider<C> {

    private final String label;
    private final String prefix;
    private final Class<C> connectionType;
    private final Supplier<C> connectionFactory;

    @Override
    public final String getLabel() {
        return label;
    }

    @Override
    public final String getPrefix() {
        return prefix;
    }

    @Override
    public final Class<C> getConnectionType() {
        return connectionType;
    }

    @Override
    public final Supplier<C> getConnectionFactory() {
        return connectionFactory;
    }

    /**
     * Creates, configures and starts the container of one connection.
     * <p>
     * The container is returned started and is owned by the registrar. When the module fails after
     * the container has been started, the container is stopped and the failure is rethrown.
     *
     * @param name       connection name
     * @param connection bound connection
     * @return started container and the properties of its endpoint
     */
    @Override
    public final StartedContainer startContainer(String name, C connection) {
        P properties = getContainerProperties(connection);
        GenericContainer<?> container = createContainer(properties);
        configureContainer(container, connection, properties);
        try {
            ContainerUtils.configureCommonsAndStart(container, properties, log);
        } catch (RuntimeException e) {
            StartedContainer.stopOnFailure(container, e);
            throw new IllegalStateException(label + " container for connection '" + name
                    + "' failed to start with image " + container.getDockerImageName(), e);
        }
        try {
            Map<String, Object> values = endpointProperties(name, connection, container);
            afterStart(name, connection, properties, container);
            log.info("Started {} container for connection '{}' with image {}", label, name,
                    container.getDockerImageName());
            return new StartedContainer(container, values);
        } catch (RuntimeException e) {
            StartedContainer.stopOnFailure(container, e);
            throw e;
        }
    }

    /**
     * Returns the container settings of a connection.
     *
     * @param connection bound connection
     * @return container settings, never {@code null}
     */
    protected abstract P getContainerProperties(C connection);

    /**
     * Creates the container instance before the common Playtika settings are applied.
     * <p>
     * The default implementation creates a plain {@link GenericContainer} from the configured
     * image. A module overrides this method only when it needs a specialized Testcontainers type.
     *
     * @param properties container settings
     * @return not started container
     */
    protected GenericContainer<?> createContainer(P properties) {
        return new GenericContainer<>(ContainerUtils.getDockerImageName(properties));
    }

    /**
     * Configures the module-specific part of the container: exposed ports, environment, command
     * and readiness check. Common Playtika settings are applied by the core after this method.
     *
     * @param container  not started container
     * @param connection bound connection
     * @param properties container settings
     */
    protected abstract void configureContainer(GenericContainer<?> container, C connection, P properties);

    /**
     * Returns the endpoint properties to publish under {@code <prefix>.<name>.*}.
     *
     * @param name       connection name
     * @param connection bound connection
     * @param container  started container
     * @return endpoint properties relative to the connection prefix
     */
    protected abstract Map<String, Object> endpointProperties(String name, C connection,
                                                              GenericContainer<?> container);

    /**
     * Initializes the module state after the container has started, for example creates buckets.
     * <p>
     * The default implementation delegates to the legacy hook without container settings. A
     * module that needs the configured port or another setting overrides this method.
     * <p>
     * A failure stops the container and fails the bootstrap.
     *
     * @param name       connection name
     * @param connection bound connection
     * @param properties container settings
     * @param container  started container
     */
    protected void afterStart(String name, C connection, P properties, GenericContainer<?> container) {
        afterStart(name, connection, container);
    }

    /**
     * Legacy hook that does not receive the container settings.
     * <p>
     * A failure stops the container and fails the bootstrap.
     *
     * @param name       connection name
     * @param connection bound connection
     * @param container  started container
     */
    @SuppressWarnings("EmptyMethod")
    protected void afterStart(String name, C connection, GenericContainer<?> container) {
    }
}
