package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * One connection declared for a test class.
 * <p>
 * The plan binds the connection, starts its container in dependency order and records the
 * specification that the fully resolved application environment must reproduce.
 *
 * @param <C> connection properties bound from the environment
 */
@RequiredArgsConstructor
final class PlannedConnection<C> {

    private final ConfigurableEnvironment environment;

    private final NamedContainerProvider<C> provider;

    private final String name;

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
     * Binds the connection and starts its container when the connection is containerized.
     *
     * @param endpoints endpoint properties of the probe
     * @param started   containers started by this probe invocation
     */
    void start(ProbeEndpoints endpoints, List<ContainerHandle> started) {
        C connection = provider.bindConnection(environment, name);
        containerized = provider.isContainerized(connection);
        specification = ConnectionSpecification.resolve(environment, provider, name);
        if (!containerized) {
            return;
        }
        ContainerRegistry.StartedHandle result = ContainerRegistry.instance().getOrStart(
                provider, name, specification.fingerprint(),
                () -> provider.startContainer(name, connection));
        handle = result.handle();
        if (result.created()) {
            started.add(handle);
        }
        endpoints.add(handle);
        endpoints.publish();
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
