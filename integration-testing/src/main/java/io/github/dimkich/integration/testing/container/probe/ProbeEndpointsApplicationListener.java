package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.lang.NonNull;

/**
 * Publishes the probe endpoints into the real application environment before config data is
 * resolved.
 * <p>
 * The listener runs right before Spring Boot's config data listener
 * ({@link ConfigDataEnvironmentPostProcessor#ORDER}), so remote imports such as Vault or a config
 * server already see the container endpoints. The property source has the highest precedence, like
 * the endpoint publication of the former bootstrap-based approach.
 */
@Slf4j
public class ProbeEndpointsApplicationListener
        implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

    @Override
    public void onApplicationEvent(@NonNull ApplicationEnvironmentPreparedEvent event) {
        ProbeResult result = ProbeContext.current();
        if (result == null || result.getHandles().isEmpty()) {
            return;
        }
        ConfigurableEnvironment environment = event.getEnvironment();
        if (BootstrapEnvironment.isBootstrap(environment)) {
            return;
        }
        if (!environment.getPropertySources().contains(ProbeEndpoints.SOURCE_NAME)) {
            result.publishEndpointsTo(environment);
            log.debug("Published container endpoint properties into the application environment");
        }
        ContainerRegistry.instance().acquire(environment, result.getHandles());
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER - 1;
    }
}
