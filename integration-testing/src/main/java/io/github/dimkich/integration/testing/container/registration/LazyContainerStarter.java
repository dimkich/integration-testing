package io.github.dimkich.integration.testing.container.registration;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.StartedContainer;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

/**
 * Fallback for a context created without the pre-Spring probe.
 * <p>
 * The container starts lazily, when the main context asks for the bean. Endpoints are published
 * before the container is returned, so dependent beans still see them, but config data that runs
 * earlier cannot use these endpoints.
 *
 * @param <C> connection properties bound from the application environment
 */
@RequiredArgsConstructor
final class LazyContainerStarter<C> {

    private final NamedContainerProvider<C> provider;

    private final ConfigurableEnvironment environment;

    /**
     * Starts the container and publishes its endpoint properties.
     *
     * @param name       connection name
     * @param connection bound connection
     * @return started container
     */
    GenericContainer<?> start(String name, C connection) {
        StartedContainer started = provider.startContainer(name, connection);
        if (started == null) {
            throw new IllegalStateException(provider.getLabel()
                    + " container for connection '" + name + "' is not started");
        }
        started.publish(environment, provider.getLabel() + "Container-" + name,
                provider.getPrefix() + "." + name);
        return started.container();
    }
}
