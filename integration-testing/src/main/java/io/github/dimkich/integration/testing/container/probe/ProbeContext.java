package io.github.dimkich.integration.testing.container.probe;

import lombok.experimental.UtilityClass;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-local state of the container probe.
 * <p>
 * The probe runs in the JUnit {@code beforeAll} callback on the same thread that later creates
 * the Spring application context. The config data gate and the endpoint listeners read the state
 * from this class. The result is also kept per test class, because the main context may be
 * refreshed later by {@code @DirtiesContext} while the thread-local value is still available.
 */
@UtilityClass
class ProbeContext {

    private static final ThreadLocal<ProbeResult> CURRENT = new ThreadLocal<>();

    private static final ThreadLocal<SkippedLocations> SKIPPED = new ThreadLocal<>();

    private static final Map<Class<?>, ProbeResult> BY_CLASS = new ConcurrentHashMap<>();

    static void open(SkippedLocations skipped) {
        SKIPPED.set(skipped);
    }

    static SkippedLocations skipped() {
        return SKIPPED.get();
    }

    static void locationSkipped(String location) {
        SkippedLocations skipped = SKIPPED.get();
        if (skipped != null) {
            skipped.add(location);
        }
    }

    static void close(ProbeResult result) {
        SKIPPED.remove();
        CURRENT.set(result);
        BY_CLASS.put(result.getTestClass(), result);
    }

    static ProbeResult current() {
        return CURRENT.get();
    }

    static ProbeResult forClass(Class<?> testClass) {
        return testClass == null ? null : BY_CLASS.get(testClass);
    }

    static void clear(Class<?> testClass) {
        CURRENT.remove();
        SKIPPED.remove();
        if (testClass != null) {
            BY_CLASS.remove(testClass);
        }
    }

    static void clearAll() {
        CURRENT.remove();
        SKIPPED.remove();
        BY_CLASS.clear();
    }

    /**
     * Remote config data locations skipped by the probe.
     * <p>
     * The probe resolves only local configuration. Every remote location is reported as loaded
     * with empty data, so mandatory imports do not fail and no network call is made. The skipped
     * locations are logged and included in reconciliation errors.
     */
    static final class SkippedLocations {

        private final Set<String> locations = Collections.synchronizedSet(new LinkedHashSet<>());

        void add(String location) {
            locations.add(location);
        }

        Set<String> getLocations() {
            synchronized (locations) {
                return Set.copyOf(locations);
            }
        }
    }
}
