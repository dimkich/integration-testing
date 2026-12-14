package io.github.dimkich.integration.testing.container.registration;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviders;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import io.github.dimkich.integration.testing.container.probe.ProbeState;
import io.github.dimkich.integration.testing.execution.junit.JunitExtension;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;

import java.util.List;

/**
 * Registers the started probe containers in the main application context.
 * <p>
 * The registrar discovers the providers enabled for the running test class and delegates to a
 * {@link NamedContainerRegistrar} for every provider. This replaces the former module bootstrap
 * configurations, so no Spring Cloud bootstrap context is needed.
 * <p>
 * The registrar also releases the containers acquired by the environment. As a
 * {@link BeanDefinitionRegistryPostProcessor} it is instantiated before ordinary beans, and
 * Spring destroys disposable beans in reverse order, so the release runs after every application
 * bean. This keeps the containers alive while Kafka producers, consumer containers, connection
 * pools and other clients are being closed, instead of stopping the containers under them.
 */
public class ContainerBeanRegistrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware, DisposableBean {

    private ConfigurableEnvironment environment;

    @Override
    public void setEnvironment(@NonNull Environment environment) {
        if (!(environment instanceof ConfigurableEnvironment configurableEnvironment)) {
            throw new IllegalStateException("Container registration requires a ConfigurableEnvironment");
        }
        this.environment = configurableEnvironment;
    }

    @Override
    public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) throws BeansException {
        Class<?> testClass = JunitExtension.getCurrentTestClass();
        if (testClass == null) {
            return;
        }
        boolean probed = ProbeState.isProbed();
        List<NamedContainerProvider<?>> providers = NamedContainerProviders.active(testClass);
        for (NamedContainerProvider<?> provider : providers) {
            new NamedContainerRegistrar<>(provider, environment, probed).register(registry);
        }
    }

    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
    }

    /**
     * Releases the probe containers acquired by the environment.
     * <p>
     * Spring destroys disposable singletons in reverse registration order. The registrar is
     * created during the bean-factory post-processing phase, before the application beans, so
     * this callback runs after Kafka producers, listener containers, data sources and other
     * clients have already been destroyed while their containers were still available.
     */
    @Override
    public void destroy() {
        if (environment != null) {
            ContainerRegistry.instance().release(environment);
        }
    }
}
