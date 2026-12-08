package io.github.dimkich.integration.testing.container;

import lombok.experimental.UtilityClass;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.support.SpringFactoriesLoader;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;

/**
 * Discovery of the named container providers enabled for a test class.
 * <p>
 * Every module registers a {@link NamedContainerProviderFactory} in
 * {@code META-INF/spring.factories}. The probe uses the active providers before Spring starts,
 * and the bean registrar uses the same discovery to expose the started containers as beans.
 */
@UtilityClass
public class NamedContainerProviders {

    /**
     * Returns the providers whose enabling annotation is present on the test class.
     * <p>
     * A factory without an activation annotation is always active.
     *
     * @param testClass test class that owns the class loader
     * @return active providers in factory order
     */
    public static List<NamedContainerProvider<?>> active(Class<?> testClass) {
        List<NamedContainerProviderFactory> factories = SpringFactoriesLoader.loadFactories(
                NamedContainerProviderFactory.class, testClass.getClassLoader());
        List<NamedContainerProvider<?>> providers = new ArrayList<>(factories.size());
        for (NamedContainerProviderFactory factory : factories) {
            Class<? extends Annotation> annotation = factory.getActivationAnnotation();
            if (annotation == null || AnnotatedElementUtils.hasAnnotation(testClass, annotation)) {
                providers.add(factory.createProvider());
            }
        }
        return providers;
    }
}
