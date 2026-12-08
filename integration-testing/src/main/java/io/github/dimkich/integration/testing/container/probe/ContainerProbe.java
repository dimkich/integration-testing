package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.DefaultsPropertiesLoader;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviders;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Pre-Spring container probe.
 * <p>
 * The probe resolves the local part of the Spring Boot config data without creating an
 * application context, starts every container declared for an enabled module and records the
 * endpoint properties. Remote config data locations are skipped, so a source that needs a
 * container can be resolved later, when the real context starts with the published endpoints.
 * <p>
 * Container declarations must be part of the local configuration. Remote sources are not
 * supported as a declaration source and are detected by the reconciliation listener.
 */
@Slf4j
@UtilityClass
public class ContainerProbe {

    /**
     * Starts the containers declared for the test class.
     * <p>
     * The method must run before the Spring test context is created. A failure stops only the
     * containers started by this invocation; containers reused from another test class stay
     * alive.
     *
     * @param testClass Spring Boot test class
     */
    public static void prepare(Class<?> testClass) {
        List<NamedContainerProvider<?>> providers = NamedContainerProviders.active(testClass);
        if (providers.isEmpty()) {
            ProbeResult result = ProbeResult.empty(testClass);
            ProbeContext.close(result);
            return;
        }
        ProbeContext.SkippedLocations skipped = new ProbeContext.SkippedLocations();
        ConfigurableEnvironment environment = ProbeEnvironment.create(testClass);
        DefaultsPropertiesLoader.applyTo(environment);
        ProbeContext.open(skipped);
        try {
            ProbeEnvironment.applyConfigData(environment, testClass);
        } catch (RuntimeException e) {
            ProbeContext.clear(testClass);
            throw new IllegalStateException("Failed to resolve the local configuration for containers "
                    + "of " + testClass.getName(), e);
        }

        ProbeResult.Builder builder = ProbeResult.builder(testClass, providers,
                List.copyOf(skipped.getLocations()));
        List<PlannedConnection<?>> planned = PlannedConnection.plan(providers, environment);
        ProbeEndpoints endpoints = new ProbeEndpoints(environment);
        List<ContainerHandle> started = new ArrayList<>();
        try {
            startContainers(planned, endpoints, started);
            for (PlannedConnection<?> connection : planned) {
                connection.finish(builder);
            }
        } catch (RuntimeException e) {
            ContainerRegistry.instance().stopIdle(started);
            ProbeContext.clear(testClass);
            throw e;
        }
        ProbeResult result = builder.build();
        ProbeContext.close(result);
        if (!result.getSkippedLocations().isEmpty()) {
            log.info("Container probe skipped remote config data locations {}",
                    result.getSkippedLocations());
        }
        log.debug("Container probe for {} resolved {} connection(s) and {} container(s)",
                testClass.getName(), result.getConnections().size(), result.getHandles().size());
    }

    /**
     * Starts containers in dependency order: a connection whose declaration references an endpoint
     * that is not published yet is retried after the other connections have started.
     */
    private static void startContainers(List<PlannedConnection<?>> connections,
                                        ProbeEndpoints endpoints,
                                        List<ContainerHandle> started) {
        List<PlannedConnection<?>> pending = new ArrayList<>(connections);
        RuntimeException lastFailure;
        while (!pending.isEmpty()) {
            boolean progress = false;
            lastFailure = null;
            for (Iterator<PlannedConnection<?>> iterator = pending.iterator(); iterator.hasNext();) {
                PlannedConnection<?> connection = iterator.next();
                try {
                    connection.start(endpoints, started);
                    iterator.remove();
                    progress = true;
                } catch (RuntimeException e) {
                    lastFailure = e;
                }
            }
            if (!progress) {
                throw new IllegalStateException(
                        "Failed to bind container declarations before Spring started. "
                                + "Container settings must be resolvable from the local configuration.",
                        lastFailure);
            }
        }
    }

    /**
     * Releases the containers of one test class that no application context acquired.
     *
     * @param testClass finished test class
     */
    public static void afterTestClass(Class<?> testClass) {
        ProbeResult result = ProbeContext.forClass(testClass);
        if (result != null) {
            ContainerRegistry.instance().stopIdle(result.getHandles());
        }
        ProbeContext.clear(testClass);
    }

    /**
     * Stops every container left in the registry. Called when the JUnit session closes.
     */
    public static void shutdown() {
        ContainerRegistry.instance().stopAll();
        ProbeContext.clearAll();
    }
}
