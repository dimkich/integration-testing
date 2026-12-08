package io.github.dimkich.integration.testing.container.registration;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.probe.ProbeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

/**
 * Registers one {@link GenericContainer} bean per containerized connection of a provider.
 * <p>
 * The container itself is started earlier, by the probe, so its endpoint properties are already
 * visible to config data and application beans. This registrar only exposes the started
 * containers as beans and validates external connections. When the probe did not run, the
 * container starts lazily through a {@link LazyContainerStarter}.
 *
 * @param <C> connection properties bound from the application environment
 */
@Slf4j
@RequiredArgsConstructor
final class NamedContainerRegistrar<C> {

    private final NamedContainerProvider<C> provider;

    private final ConfigurableEnvironment environment;

    private final boolean probed;

    /**
     * Registers the container beans of the provider.
     *
     * @param registry bean definition registry
     */
    void register(BeanDefinitionRegistry registry) {
        for (String name : ConnectionNames.from(environment, provider.getPrefix())) {
            ConnectionNames.validate(provider.getLabel(), name);
            C connection = provider.bindConnection(environment, name);
            if (provider.isContainerized(connection)) {
                registerContainer(registry, name, connection);
            } else if (!probed) {
                provider.initializeExternal(name, connection);
            }
        }
    }

    @SuppressWarnings("resource")
    private void registerContainer(BeanDefinitionRegistry registry, String name, C connection) {
        String beanName = provider.getContainerBeanName(name);
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }
        RootBeanDefinition definition = new RootBeanDefinition(GenericContainer.class);
        if (probed) {
            GenericContainer<?> container = ProbeState.findContainer(provider.getLabel(), name);
            if (container == null) {
                throw new IllegalStateException(provider.getLabel() + " connection '" + name
                        + "' is containerized, but the probe did not start a container for it. "
                        + "Container declarations must be available in the local configuration.");
            }
            definition.setInstanceSupplier(() -> container);
        } else {
            LazyContainerStarter<C> starter = new LazyContainerStarter<>(provider, environment);
            definition.setInstanceSupplier(() -> starter.start(name, connection));
            definition.setDestroyMethodName("stop");
        }
        registry.registerBeanDefinition(beanName, definition);
        log.debug("Registered {} container bean '{}'", provider.getLabel(), beanName);
    }
}
