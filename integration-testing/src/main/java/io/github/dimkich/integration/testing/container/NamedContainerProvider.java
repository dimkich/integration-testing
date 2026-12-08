package io.github.dimkich.integration.testing.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Module-specific part of named container support.
 * <p>
 * The core probe discovers connection names, binds their settings and starts one
 * {@link GenericContainer} per containerized connection before the application context exists.
 * The provider supplies the module-specific container setup. The standard Playtika implementation
 * is {@link AbstractNamedContainerProvider}.
 *
 * @param <C> connection properties bound from the local configuration
 */
@SuppressWarnings("SameReturnValue")
public interface NamedContainerProvider<C> {

    /**
     * Human-readable connection type used in error messages, for example {@code S3}.
     *
     * @return connection type label
     */
    String getLabel();

    /**
     * Connection map prefix without a trailing dot, for example
     * {@code integration.testing.s3.connections}.
     *
     * @return connection map prefix
     */
    String getPrefix();

    /**
     * Connection properties type bound from {@code <prefix>.<name>}.
     *
     * @return connection properties type
     */
    Class<C> getConnectionType();

    /**
     * Creates a default connection for an empty YAML entry.
     *
     * @return default connection factory
     */
    Supplier<C> getConnectionFactory();

    /**
     * Binds the settings of one connection from {@code <prefix>.<name>}.
     * <p>
     * An empty YAML entry has no child properties and is fully defaulted, so the binder must not
     * be called for it.
     *
     * @param environment application environment
     * @param name        connection name
     * @return bound connection
     */
    default C bindConnection(ConfigurableEnvironment environment, String name) {
        if (ConnectionNames.hasDescendants(environment, getPrefix(), name)) {
            return Binder.get(environment)
                    .bind(getPrefix() + "." + name, getConnectionType())
                    .orElseGet(getConnectionFactory());
        }
        return getConnectionFactory().get();
    }

    /**
     * Returns whether the connection uses a container.
     *
     * @param connection bound connection
     * @return {@code true} when the connection uses a container
     */
    boolean isContainerized(C connection);

    /**
     * Returns connection properties that define the container specification.
     * <p>
     * The probe fingerprints these properties to reuse an already started container and the
     * reconciliation compares the fingerprint with the fully resolved application environment.
     * A module must list every connection property that affects the container or the choice
     * between a container and an external endpoint, for example {@code container}, {@code host}
     * and credentials published into the container.
     * <p>
     * The default covers the container block itself.
     *
     * @return property names relative to the connection prefix
     */
    default Set<String> getSpecificationProperties() {
        return Set.of("container");
    }

    /**
     * Starts the container of one connection.
     * <p>
     * The container is returned started and is owned by the registrar. If the implementation
     * fails after the container has been started, it must stop the container and rethrow.
     *
     * @param name       connection name
     * @param connection bound connection
     * @return started container and the properties of its endpoint
     */
    StartedContainer startContainer(String name, C connection);

    /**
     * Initializes an external connection that does not use a container.
     *
     * @param name       connection name
     * @param connection bound connection
     */
    default void initializeExternal(String name, C connection) {
    }

    /**
     * Returns the bean name of the container. The default includes the label so containers of
     * different modules do not clash when they share a connection name.
     *
     * @param name connection name
     * @return container bean name
     */
    default String getContainerBeanName(String name) {
        return getLabel().toLowerCase(Locale.ROOT) + "Container-" + name;
    }
}
