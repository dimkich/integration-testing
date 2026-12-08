package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import org.springframework.boot.context.event.ApplicationPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.lang.NonNull;

/**
 * Verifies that the fully resolved application configuration still declares the same containers
 * that the probe started.
 * <p>
 * Remote config sources are not available during the probe and may change a connection
 * declaration. Instead of silently using a container with a different specification, the
 * application fails with a message that points to the local configuration requirement.
 */
public class ProbeReconciliationListener
        implements ApplicationListener<ApplicationPreparedEvent>, Ordered {

    @Override
    public void onApplicationEvent(@NonNull ApplicationPreparedEvent event) {
        ProbeResult result = ProbeContext.current();
        if (result == null || result.isEmpty()) {
            return;
        }
        ConfigurableEnvironment environment = event.getApplicationContext().getEnvironment();
        if (BootstrapEnvironment.isBootstrap(environment)) {
            return;
        }
        ProbeReconciler.Report report = new ProbeReconciler(result, environment).reconcile();
        if (report.isEmpty()) {
            return;
        }
        ContainerRegistry.instance().stopIdle(result.getHandles());
        throw new IllegalStateException(report.message());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
