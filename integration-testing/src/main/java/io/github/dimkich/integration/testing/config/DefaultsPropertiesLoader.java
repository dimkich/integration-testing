package io.github.dimkich.integration.testing.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

import java.io.IOException;

/**
 * Adds the framework defaults from {@code integration-testing.properties} as the lowest priority
 * property source.
 * <p>
 * The defaults used to be imported by a Spring Cloud bootstrap {@code @PropertySource}. Bootstrap
 * is no longer supported, so the same resource is applied by an
 * {@link ApplicationEnvironmentPreparedEvent} listener. The listener order is
 * {@link Ordered#LOWEST_PRECEDENCE}, so the source is added after config data and never overrides
 * user settings.
 * <p>
 * The probe applies the same defaults explicitly through {@link #applyTo(ConfigurableEnvironment)}
 * before it resolves container declarations.
 */
public class DefaultsPropertiesLoader
        implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

    /**
     * Name of the property source added by this loader.
     */
    public static final String PROPERTY_SOURCE_NAME = "integration-testing-defaults";

    private static final String RESOURCE_LOCATION = "classpath:integration-testing.properties";

    /**
     * Adds the framework defaults to the environment if they are not present yet.
     *
     * @param environment environment to update
     */
    public static void applyTo(ConfigurableEnvironment environment) {
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        try {
            environment.getPropertySources().addLast(
                    new ResourcePropertySource(PROPERTY_SOURCE_NAME, RESOURCE_LOCATION));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read framework defaults from "
                    + RESOURCE_LOCATION, e);
        }
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        applyTo(event.getEnvironment());
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
