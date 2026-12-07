package io.github.dimkich.integration.testing.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.execution.junit.JunitExtension;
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

import java.lang.annotation.Annotation;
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
 * Container registration can be gated by the enabling test annotation of the current test. The
 * registrar asks {@link JunitExtension} whether the running test class has that annotation, so a
 * test that does not use the module does not start its containers even when the bootstrap
 * configuration declares connections.
 * <p>
 * Connection settings are read from {@code bootstrap.yml} (or {@code bootstrap-<profile>.yml}),
 * because Spring Cloud creates the bootstrap environment before {@code application.yml} is loaded.
 *
 * @param <C> connection properties bound during the bootstrap phase
 */
@Slf4j
public class NamedContainerRegistrar<C> implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

    private final NamedContainerProvider<C> provider;

    private final Class<? extends Annotation> activationAnnotation;

    private ConfigurableEnvironment environment;

    /**
     * Creates a registrar that always registers containerized connections.
     *
     * @param provider module-specific part of the container bootstrap
     */
    public NamedContainerRegistrar(NamedContainerProvider<C> provider) {
        this(provider, null);
    }

    /**
     * Creates a registrar that registers containerized connections only when the running test
     * class is annotated with the given annotation.
     *
     * @param provider             module-specific part of the container bootstrap
     * @param activationAnnotation enabling test annotation of the module; {@code null} means
     *                             that the registrar is always active
     */
    public NamedContainerRegistrar(NamedContainerProvider<C> provider,
                                   Class<? extends Annotation> activationAnnotation) {
        this.provider = provider;
        this.activationAnnotation = activationAnnotation;
    }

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
        if (activationAnnotation != null && !JunitExtension.isAnnotationPresent(activationAnnotation)) {
            log.debug("{} container bootstrap is inactive: test class is not annotated with @{}",
                    provider.getLabel(), activationAnnotation.getSimpleName());
            return;
        }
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
