package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.StartedContainer;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * One connection declared for a test class.
 * <p>
 * The plan binds the connection, starts its container in a dependency wave and records the
 * specification that the fully resolved application environment must reproduce.
 *
 * @param <C> connection properties bound from the environment
 */
@RequiredArgsConstructor
final class PlannedConnection<C> {

    private final ConfigurableEnvironment environment;

    private final NamedContainerProvider<C> provider;

    private final String name;

    private C connection;

    private boolean containerized;

    private ConnectionSpecification specification;

    private ContainerHandle handle;

    /**
     * Plans every connection of the active providers.
     *
     * @param providers   active providers
     * @param environment probe environment
     * @return planned connections
     */
    static List<PlannedConnection<?>> plan(List<NamedContainerProvider<?>> providers,
                                           ConfigurableEnvironment environment) {
        List<PlannedConnection<?>> connections = new ArrayList<>();
        for (NamedContainerProvider<?> provider : providers) {
            for (String name : ConnectionNames.from(environment, provider.getPrefix())) {
                ConnectionNames.validate(provider.getLabel(), name);
                connections.add(new PlannedConnection<>(environment, provider, name));
            }
        }
        return connections;
    }

    /**
     * Binds the connection and resolves its container specification.
     * <p>
     * The method runs on the probe thread. A declaration that references an endpoint which is not
     * published yet fails here and is retried in the next wave.
     */
    void bind() {
        connection = provider.bindConnection(environment, name);
        containerized = provider.isContainerized(connection);
        specification = ConnectionSpecification.resolve(environment, provider, name);
    }

    /**
     * Returns whether the bound connection uses a container.
     *
     * @return {@code true} when the connection is containerized
     */
    boolean isContainerized() {
        return containerized;
    }

    /**
     * Returns the container of the connection.
     *
     * @return started container handle or {@code null} for an external connection
     */
    ContainerHandle handle() {
        return handle;
    }

    /**
     * Returns an already started container of the connection.
     *
     * @return existing handle or {@code null}
     */
    ContainerHandle findExisting() {
        return ContainerRegistry.instance().find(provider, name, specification.fingerprint());
    }

    /**
     * Attaches an already started container to the connection.
     *
     * @param containerHandle existing handle
     */
    void attach(ContainerHandle containerHandle) {
        handle = containerHandle;
    }

    /**
     * Starts and registers the container of a bound connection.
     * <p>
     * The method runs on a worker thread and does not touch the environment. The container is
     * registered as soon as it starts, so a failure of another container of the same wave can
     * still stop it.
     *
     * @param started containers started by this probe invocation
     */
    void startContainer(List<ContainerHandle> started) {
        StartedContainer startedContainer = provider.startContainer(name, connection);
        ContainerRegistry.StartedHandle result = ContainerRegistry.instance().register(
                provider, name, specification.fingerprint(), startedContainer);
        handle = result.handle();
        if (result.created()) {
            started.add(handle);
        }
    }

    /**
     * Verifies that the specification did not change and records the connection in the result.
     *
     * @param builder result builder
     */
    void finish(ProbeResult.Builder builder) {
        C connection = provider.bindConnection(environment, name);
        ConnectionSpecification current = ConnectionSpecification.resolve(environment, provider, name);
        if (!specification.matches(current)) {
            throw new IllegalStateException(provider.getLabel() + " connection '" + name
                    + "' changed while probing; container properties must not depend on "
                    + "values published by another container. start=[" + specification.canonical()
                    + "] finish=[" + current.canonical() + "]");
        }
        builder.addSpec(new ProbeResult.ConnectionSpec(provider.getLabel(), name, containerized,
                specification));
        if (containerized) {
            builder.addHandle(handle);
        } else {
            provider.initializeExternal(name, connection);
        }
    }
}
