package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.DefaultsPropertiesLoader;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviders;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerRegistry;
import io.github.dimkich.integration.testing.execution.TestExecutionPool;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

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
        start(testClass).await();
    }

    /**
     * Starts the containers of the test class in the background.
     * <p>
     * The probe is independent of the Byte Buddy installation, so the caller can run both in
     * parallel and join the containers before the Spring test context is created. The probe result
     * is published on the thread that calls {@link Preparation#await()}, because the endpoint
     * listeners read it from a thread local during context creation.
     *
     * @param testClass Spring Boot test class
     * @return handle of the running probe
     */
    public static Preparation start(Class<?> testClass) {
        Preparation preparation = new Preparation(testClass);
        preparation.start();
        return preparation;
    }

    private static ProbeResult probe(Class<?> testClass) {
        long configStart = TestTimings.start();
        List<NamedContainerProvider<?>> providers = NamedContainerProviders.active(testClass);
        if (providers.isEmpty()) {
            TestTimings.stop("startup.probe.config", configStart);
            return ProbeResult.empty(testClass);
        }
        ProbeContext.SkippedLocations skipped = new ProbeContext.SkippedLocations();
        long createStart = TestTimings.start();
        ConfigurableEnvironment environment = ProbeEnvironment.create(testClass);
        DefaultsPropertiesLoader.applyTo(environment);
        TestTimings.stop("startup.probe.config.environment", createStart);
        ProbeContext.open(skipped);
        try {
            long configDataStart = TestTimings.start();
            ProbeEnvironment.applyConfigData(environment, testClass);
            TestTimings.stop("startup.probe.config.config-data", configDataStart);
        } catch (RuntimeException e) {
            ProbeContext.clear(testClass);
            throw new IllegalStateException("Failed to resolve the local configuration for containers "
                    + "of " + testClass.getName(), e);
        }

        long planStart = TestTimings.start();
        ProbeResult.Builder builder = ProbeResult.builder(testClass, providers,
                List.copyOf(skipped.getLocations()));
        List<PlannedConnection<?>> planned = PlannedConnection.plan(providers, environment);
        ProbeEndpoints endpoints = new ProbeEndpoints(environment);
        TestTimings.stop("startup.probe.config.plan", planStart);
        TestTimings.stop("startup.probe.config", configStart);
        List<ContainerHandle> started = new CopyOnWriteArrayList<>();
        long containersStart = TestTimings.start();
        try {
            startContainers(planned, endpoints, started);
            for (PlannedConnection<?> connection : planned) {
                connection.finish(builder);
            }
        } catch (RuntimeException e) {
            ContainerRegistry.instance().stopIdle(started);
            ProbeContext.clear(testClass);
            throw e;
        } finally {
            TestTimings.stop("startup.probe.containers", containersStart);
        }
        ProbeResult result = builder.build();
        if (!result.getSkippedLocations().isEmpty()) {
            log.info("Container probe skipped remote config data locations {}",
                    result.getSkippedLocations());
        }
        log.debug("Container probe for {} resolved {} connection(s) and {} container(s)",
                testClass.getName(), result.getConnections().size(), result.getHandles().size());
        return result;
    }

    /**
     * Handle of a probe that runs in the background.
     */
    public static final class Preparation {
        private final Class<?> testClass;
        private final FutureTask<ProbeResult> task;

        private Preparation(Class<?> testClass) {
            this.testClass = testClass;
            this.task = new FutureTask<>(() -> {
                long probeStart = TestTimings.start();
                try {
                    return probe(testClass);
                } finally {
                    TestTimings.stop("startup.containers", probeStart);
                }
            });
        }

        private void start() {
            Thread thread = new Thread(task, "container-probe");
            thread.setDaemon(true);
            thread.start();
        }

        /**
         * Waits for the probe and publishes its result on the current thread.
         */
        public void await() {
            ProbeResult result;
            try {
                result = task.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                ProbeContext.clear(testClass);
                throw new IllegalStateException("Interrupted while waiting for containers of "
                        + testClass.getName(), e);
            } catch (ExecutionException e) {
                ProbeContext.clear(testClass);
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException runtime) {
                    throw runtime;
                }
                if (cause instanceof Error error) {
                    throw error;
                }
                throw new IllegalStateException("Failed to start containers of "
                        + testClass.getName(), cause);
            }
            ProbeContext.close(result);
        }

        /**
         * Waits for the probe and stops the containers it started, for example when another part
         * of the test setup has failed.
         */
        public void abort() {
            try {
                ProbeResult result = task.get();
                ContainerRegistry.instance().stopIdle(result.getHandles());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException ignored) {
                // the probe has already stopped the containers it managed to start
            } finally {
                ProbeContext.clear(testClass);
            }
        }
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
     * Stops the containers that no application context acquired. Called when the JUnit session
     * closes.
     * <p>
     * Spring Test caches application contexts and closes them later, at JVM shutdown. A container
     * acquired by such a context stays alive until the context destruction hook releases it, so
     * the clients of the context are closed while the server is still available.
     */
    public static void shutdown() {
        ContainerRegistry.instance().stopIdle();
        ProbeContext.clearAll();
    }
}
