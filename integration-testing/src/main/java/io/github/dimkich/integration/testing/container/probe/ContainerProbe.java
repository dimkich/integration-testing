package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.DefaultsPropertiesLoader;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviders;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerContexts;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import io.github.dimkich.integration.testing.execution.TestExecutionPool;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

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
        List<ContainerHandle> started = new CopyOnWriteArrayList<>();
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
     * Starts containers in dependency waves.
     * <p>
     * The connections are bound on the probe thread. Independent containers of one wave start in
     * parallel on the shared execution pool; a connection whose declaration references an endpoint
     * that is not published yet is retried after the wave. Endpoints of already started containers
     * are published immediately, so a dependent connection can bind without starting anything.
     *
     * @param connections planned connections
     * @param endpoints   endpoint properties of the probe
     * @param started     containers started by this probe invocation
     */
    private static void startContainers(List<PlannedConnection<?>> connections,
                                        ProbeEndpoints endpoints,
                                        List<ContainerHandle> started) {
        List<PlannedConnection<?>> pending = new ArrayList<>(connections);
        while (!pending.isEmpty()) {
            List<PlannedConnection<?>> wave = new ArrayList<>();
            RuntimeException lastFailure = null;
            boolean progress = false;
            for (Iterator<PlannedConnection<?>> iterator = pending.iterator(); iterator.hasNext();) {
                PlannedConnection<?> connection = iterator.next();
                try {
                    connection.bind();
                } catch (RuntimeException e) {
                    lastFailure = e;
                    continue;
                }
                iterator.remove();
                progress = true;
                if (!connection.isContainerized()) {
                    continue;
                }
                ContainerHandle existing = connection.findExisting();
                if (null == existing) {
                    wave.add(connection);
                } else {
                    connection.attach(existing);
                    endpoints.add(existing);
                    endpoints.publish();
                }
            }
            if (!wave.isEmpty()) {
                ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
                TestExecutionPool.instance().invokeAll(wave, connection -> {
                    Thread thread = Thread.currentThread();
                    ClassLoader previous = thread.getContextClassLoader();
                    thread.setContextClassLoader(contextClassLoader);
                    try {
                        connection.startContainer(started);
                        return null;
                    } finally {
                        thread.setContextClassLoader(previous);
                    }
                });
                for (PlannedConnection<?> connection : wave) {
                    endpoints.add(connection.handle());
                }
                endpoints.publish();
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
     * Closes the clients of the live application contexts and stops every container left in the
     * registry. Called when the JUnit session closes.
     * <p>
     * The contexts are notified before the containers stop, so an open client never tries to
     * reconnect to a stopped server during the JVM shutdown.
     */
    public static void shutdown() {
        ContainerContexts.beforeContainerStop();
        ContainerRegistry.instance().stopAll();
        ProbeContext.clearAll();
    }
}
