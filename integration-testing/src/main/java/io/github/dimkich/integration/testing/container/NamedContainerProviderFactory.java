package io.github.dimkich.integration.testing.container;

import java.lang.annotation.Annotation;

/**
 * Factory registered in {@code META-INF/spring.factories} by a module that starts named
 * containers.
 * <p>
 * The core probe loads every factory before Spring starts, checks
 * {@link #getActivationAnnotation()} on the running test class and starts the declared containers.
 * The main context uses the same factories to register the already started containers as beans.
 * <p>
 * A factory is the only module entry point for container support: there is no bootstrap
 * configuration and no Spring context is created before the application under test.
 */
public interface NamedContainerProviderFactory {

    /**
     * Test annotation that enables the module, for example {@code EnableTestKafka}.
     *
     * @return activation annotation
     */
    Class<? extends Annotation> getActivationAnnotation();

    /**
     * Creates the module-specific provider.
     *
     * @return container provider
     */
    NamedContainerProvider<?> createProvider();
}
