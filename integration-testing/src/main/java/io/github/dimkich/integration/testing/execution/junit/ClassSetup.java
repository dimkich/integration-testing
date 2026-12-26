package io.github.dimkich.integration.testing.execution.junit;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.container.probe.ContainerProbe;
import io.github.dimkich.integration.testing.initialization.Failure;
import io.github.dimkich.integration.testing.instrumentation.InstrumentationManager;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Preparation of a test class that can start as soon as JUnit reports the class, before the
 * {@code beforeAll} callbacks of other extensions.
 * <p>
 * Container startup and Byte Buddy installation are independent of third-party extensions. An
 * extension such as Testcontainers can take tens of seconds to start its own containers in
 * {@code beforeAll}; starting our work earlier overlaps the two instead of adding them up. The
 * early work also installs the instrumentation before those extensions load their classes, which
 * keeps the retroactive retransformation scan small.
 * <p>
 * The instrumentation and the container probe run sequentially on one background thread. Byte
 * Buddy installs the transformer and then scans the already loaded classes, and the scan loads
 * classes of the framework and of the expression rules. A class loaded by another thread while
 * the transformer is being installed enters the transformer and can load further classes, so two
 * threads would load classes concurrently with the transformer. The JVM takes class loader and
 * signed jar verification locks in an order that can deadlock in that situation: the probe thread
 * initialized a security provider while the instrumentation thread verified a signed jar. Keeping
 * both phases on one thread removes the concurrent class loading; the overlap with third-party
 * extensions is preserved because the background thread still starts before their callbacks.
 */
@Slf4j
final class ClassSetup {
    private static final Map<Class<?>, ClassSetup> EARLY = new ConcurrentHashMap<>();

    private final Class<?> testClass;
    private final FutureTask<Void> preparation;
    private final AtomicReference<ContainerProbe.Preparation> containers = new AtomicReference<>();

    private ClassSetup(Class<?> testClass) {
        this.testClass = testClass;
        this.preparation = new FutureTask<>(() -> {
            TestTimings.measure("startup.instrumentation", () -> InstrumentationManager.install(testClass));
            containers.set(ContainerProbe.start(testClass));
            return null;
        });
    }

    /**
     * Starts the preparation of the test class if the class uses the integration testing library.
     *
     * @param testClass test class that is about to start
     */
    static void startEarly(Class<?> testClass) {
        if (!AnnotatedElementUtils.hasAnnotation(testClass, IntegrationTesting.class)) {
            return;
        }
        EARLY.computeIfAbsent(testClass, ClassSetup::startNew);
    }

    /**
     * Takes the early preparation of the test class.
     *
     * @param testClass test class
     * @return running preparation, or {@code null} when it was not started early
     */
    static ClassSetup take(Class<?> testClass) {
        return EARLY.remove(testClass);
    }

    /**
     * Stops a preparation that was never consumed, for example when another extension failed
     * before the test class could start.
     *
     * @param testClass test class
     */
    static void abortEarly(Class<?> testClass) {
        ClassSetup setup = EARLY.remove(testClass);
        if (setup != null) {
            setup.abort();
        }
    }

    /**
     * Stops all preparations that were never consumed.
     */
    static void abortAll() {
        for (Class<?> testClass : new ArrayList<>(EARLY.keySet())) {
            abortEarly(testClass);
        }
    }

    /**
     * Creates a preparation and starts the background thread. The thread installs the
     * instrumentation first and starts the container probe afterward, because both phases load
     * classes and must not run concurrently with the transformer installation.
     *
     * @param testClass test class
     * @return running preparation
     */
    static ClassSetup create(Class<?> testClass) {
        ClassSetup setup = new ClassSetup(testClass);
        Thread thread = new Thread(setup.preparation, "class-setup");
        thread.setDaemon(true);
        thread.start();
        return setup;
    }

    private static ClassSetup startNew(Class<?> testClass) {
        return create(testClass);
    }

    /**
     * Waits for the instrumentation and containers and publishes the probe result on the current
     * thread, because the endpoint listeners read it from a thread local during context creation.
     */
    void await() {
        try {
            preparation.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            IllegalStateException failure = new IllegalStateException("Interrupted while installing "
                    + "instrumentation for " + testClass.getName(), e);
            Failure.suppress(failure, InstrumentationManager::clear);
            throw failure;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                Failure.suppress(runtime, InstrumentationManager::clear);
                throw runtime;
            }
            if (cause instanceof Error error) {
                Failure.suppress(error, InstrumentationManager::clear);
                throw error;
            }
            IllegalStateException failure = new IllegalStateException("Failed to install instrumentation for "
                    + testClass.getName(), cause);
            Failure.suppress(failure, InstrumentationManager::clear);
            throw failure;
        }
        ContainerProbe.Preparation probe = containers.get();
        if (probe != null) {
            try {
                probe.await();
            } catch (RuntimeException | Error e) {
                Failure.suppress(e, InstrumentationManager::clear);
                throw e;
            }
        }
    }

    /**
     * Waits for the preparation and stops everything it started.
     */
    void abort() {
        try {
            preparation.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            log.debug("Instrumentation of {} failed during abort", testClass.getName(), e.getCause());
        }
        ContainerProbe.Preparation probe = containers.getAndSet(null);
        if (probe != null) {
            probe.abort();
        }
        try {
            InstrumentationManager.clear();
        } catch (RuntimeException | Error e) {
            log.warn("Failed to clean up instrumentation of {}", testClass.getName(), e);
        }
    }
}
