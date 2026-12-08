package io.github.dimkich.integration.testing.container.probe;

import lombok.experimental.UtilityClass;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

/**
 * Detection of the Spring Cloud bootstrap environment.
 * <p>
 * A consumer application may keep its own Spring Cloud bootstrap for remote configuration. The
 * bootstrap context is a separate Spring application: its environment contains only bootstrap
 * files, so it must not acquire probe containers or be reconciled with the probe.
 */
@UtilityClass
class BootstrapEnvironment {

    private static final String BOOTSTRAP_PROPERTY_SOURCE = "bootstrap";

    /**
     * Returns whether the environment belongs to a Spring Cloud bootstrap context.
     * <p>
     * Spring Cloud adds a {@link MapPropertySource} named {@code bootstrap} to the bootstrap
     * environment. The main environment receives a {@code BootstrapPropertySource} with the same
     * name instead, so the type check distinguishes the two without a Spring Cloud dependency.
     *
     * @param environment application environment
     * @return {@code true} for a bootstrap environment
     */
    static boolean isBootstrap(ConfigurableEnvironment environment) {
        PropertySource<?> source = environment.getPropertySources().get(BOOTSTRAP_PROPERTY_SOURCE);
        return source instanceof MapPropertySource;
    }
}
