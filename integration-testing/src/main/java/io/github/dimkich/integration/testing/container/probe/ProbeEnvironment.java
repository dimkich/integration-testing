package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.experimental.UtilityClass;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.RandomValuePropertySource;
import org.springframework.boot.test.context.SpringBootTestContextBootstrapper;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.test.context.BootstrapContext;
import org.springframework.test.context.MergedContextConfiguration;
import org.springframework.test.context.cache.DefaultCacheAwareContextLoaderDelegate;
import org.springframework.test.context.support.DefaultBootstrapContext;
import org.springframework.test.context.support.TestPropertySourceUtils;

/**
 * Builds the environment of the pre-Spring probe.
 * <p>
 * The environment contains the same test inputs that {@code SpringBootContextLoader} applies
 * before config data: active profiles, {@code @TestPropertySource} resources and inlined
 * properties, including {@code @SpringBootTest(properties)}. Config data is then resolved by
 * Spring Boot itself, so profiles, local imports and profile-specific files behave exactly as in
 * the real application.
 * <p>
 * Inputs that are only available from a running context are not supported: {@code @PropertySource}
 * on application configuration classes, {@code @DynamicPropertySource}, property source locators
 * and environment post-processors that need a bean.
 */
@UtilityClass
class ProbeEnvironment {

    /**
     * Creates and populates the probe environment for a test class.
     *
     * @param testClass Spring Boot test class
     * @return populated environment, config data is not applied yet
     */
    static ConfigurableEnvironment create(Class<?> testClass) {
        long mergedStart = TestTimings.start();
        MergedContextConfiguration configuration = mergedConfiguration(testClass);
        TestTimings.stop("startup.probe.config.merged", mergedStart);
        ConfigurableEnvironment environment = new StandardEnvironment();
        RandomValuePropertySource.addToEnvironment(environment);
        String[] profiles = configuration.getActiveProfiles();
        if (profiles.length > 0) {
            environment.setActiveProfiles(profiles);
            String[] pairs = new String[profiles.length];
            for (int i = 0; i < profiles.length; i++) {
                pairs[i] = "spring.profiles.active[" + i + "]=" + profiles[i];
            }
            TestPropertyValues.of(pairs).applyTo(environment, TestPropertyValues.Type.MAP,
                    "active-test-profiles");
        }
        DefaultResourceLoader resourceLoader =
                new DefaultResourceLoader(testClass.getClassLoader());
        TestPropertySourceUtils.addPropertiesFilesToEnvironment(environment, resourceLoader,
                configuration.getPropertySourceLocations());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(environment,
                configuration.getPropertySourceProperties());
        return environment;
    }

    /**
     * Applies Spring Boot config data with the test class loader as the context class loader.
     * <p>
     * The one-argument {@code applyTo} method is the only overload whose signature is stable
     * across the supported Spring Boot lines. It creates its own resource loader, so the test
     * class loader is set temporarily to resolve test resources exactly as before.
     *
     * @param environment probe environment
     * @param testClass   test class that owns the class loader
     */
    static void applyConfigData(ConfigurableEnvironment environment, Class<?> testClass) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(testClass.getClassLoader());
        try {
            ConfigDataEnvironmentPostProcessor.applyTo(environment);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static MergedContextConfiguration mergedConfiguration(Class<?> testClass) {
        SpringBootTestContextBootstrapper bootstrapper = new SpringBootTestContextBootstrapper();
        BootstrapContext bootstrapContext = new DefaultBootstrapContext(testClass,
                new DefaultCacheAwareContextLoaderDelegate());
        bootstrapper.setBootstrapContext(bootstrapContext);
        return bootstrapper.buildMergedContextConfiguration();
    }
}
