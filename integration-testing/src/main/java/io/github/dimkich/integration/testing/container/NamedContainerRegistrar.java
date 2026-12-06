package io.github.dimkich.integration.testing.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;
import org.testcontainers.containers.GenericContainer;

import java.util.Set;

/**
 * Registers one {@link GenericContainer} bean per containerized connection during the Spring
 * Cloud bootstrap phase.
 * <p>
 * The bootstrap phase runs before the main application context, so the real endpoints published
 * under {@code <prefix>.<name>.*} are visible to application beans and Spring components.
 * Registering real bean definitions lets the Playtika Docker presence marker, {@code depends-on}
 * post-processor and {@code AllContainers} lifecycle see the containers.
 * <p>
 * Connection settings are read from {@code bootstrap.yml} (or {@code bootstrap-<profile>.yml}),
 * because Spring Cloud creates the bootstrap environment before {@code application.yml} is loaded.
 *
 * @param <C> connection properties bound during the bootstrap phase
 */
@Slf4j
@RequiredArgsConstructor
public class NamedContainerRegistrar<C> implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

    private final NamedContainerProvider<C> provider;

    private ConfigurableEnvironment environment;

    @Override
    public void setEnvironment(@NonNull Environment environment) {
        if (!(environment instanceof ConfigurableEnvironment configurableEnvironment)) {
            throw new IllegalStateException(provider.getLabel()
                    + " container bootstrap requires a ConfigurableEnvironment");
        }
        this.environment = configurableEnvironment;
    }

    @Override
    public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) throws BeansException {
        Set<String> connectionNames = ConnectionNames.from(environment, provider.getPrefix());
        for (String name : connectionNames) {
            ConnectionNames.validate(provider.getLabel(), name);
            C connection = provider.bindConnection(environment, name);
            if (provider.isContainerized(connection)) {
                registerContainer(registry, name, connection);
            } else {
                provider.initializeExternal(name, connection);
            }
        }
    }

    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
    }

    /**
     * Registers the container bean of one connection.
     * <p>
     * The bean is started lazily, when the main context asks for it. The started container
     * publishes its endpoint properties before it is returned, so the properties are already
     * visible to the beans that depend on the container.
     */
    @SuppressWarnings("resource")
    private void registerContainer(BeanDefinitionRegistry registry, String name, C connection) {
        String beanName = provider.getContainerBeanName(name);
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }
        RootBeanDefinition definition = new RootBeanDefinition(GenericContainer.class);
        definition.setInstanceSupplier(() -> {
            StartedContainer started = provider.startContainer(name, connection);
            if (started == null || started.container() == null) {
                throw new IllegalStateException(provider.getLabel()
                        + " container for connection '" + name + "' is not started");
            }
            started.publish(environment, provider.getLabel() + "Container-" + name,
                    provider.getPrefix() + "." + name);
            return started.container();
        });
        definition.setDestroyMethodName("stop");
        registry.registerBeanDefinition(beanName, definition);
        log.debug("Registered {} container bean '{}'", provider.getLabel(), beanName);
    }
}
