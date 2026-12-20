package io.github.dimkich.integration.testing.util;

import eu.ciechanowiec.sneakyfun.SneakyRunnable;
import eu.ciechanowiec.sneakyfun.SneakySupplier;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Collects phase durations of an integration test class.
 * <p>
 * The collector is disabled by default and is turned on with the
 * {@code integration.testing.timing} system property. It is a diagnostic tool used to find out
 * where the time of a test class goes; it does not affect the test execution when disabled.
 */
@Slf4j
@UtilityClass
public class TestTimings {
    private static final String ENABLED_PROPERTY = "integration.testing.timing";
    private static final boolean ENABLED = Boolean.getBoolean(ENABLED_PROPERTY);
    private static final Map<String, Stats> STATS = new ConcurrentHashMap<>();
    private static final Map<String, Long> MARKS = new ConcurrentHashMap<>();

    /**
     * Returns whether timing collection is enabled.
     *
     * @return {@code true} when the {@code integration.testing.timing} system property is set
     */
    public static boolean isEnabled() {
        return ENABLED;
    }

    /**
     * Returns a short stable component name for a per-component timing phase, with
     * CGLIB and lambda suffixes stripped.
     *
     * @param component timed component
     * @return the component name
     */
    public static String componentName(Object component) {
        String name = component.getClass().getSimpleName();
        int suffix = name.indexOf("$$");
        if (suffix > 0) {
            name = name.substring(0, suffix);
        }
        return name.isEmpty() ? "anonymous" : name;
    }

    /**
     * Starts a measured phase.
     *
     * @return start timestamp in nanoseconds, or {@code 0} when timing is disabled
     */
    public static long start() {
        return ENABLED ? System.nanoTime() : 0L;
    }

    /**
     * Finishes a measured phase and stores its duration.
     *
     * @param phase      phase name
     * @param startNanos value returned by {@link #start()}
     */
    public static void stop(String phase, long startNanos) {
        if (!ENABLED || startNanos == 0L) {
            return;
        }
        STATS.computeIfAbsent(phase, key -> new Stats()).add(System.nanoTime() - startNanos);
    }

    /**
     * Executes an action and records its duration under the given phase name.
     *
     * @param phase  phase name
     * @param action action to execute
     */
    @SneakyThrows
    public static void measure(String phase, SneakyRunnable<?> action) {
        long startNanos = start();
        try {
            action.run();
        } finally {
            stop(phase, startNanos);
        }
    }

    /**
     * Executes an action, records its duration and returns the action result.
     *
     * @param phase  phase name
     * @param action action to execute
     * @param <T>    action result type
     * @return action result
     */
    @SneakyThrows
    public static <T> T measureValue(String phase, SneakySupplier<T, Exception> action) {
        long startNanos = start();
        try {
            return action.get();
        } finally {
            stop(phase, startNanos);
        }
    }

    /**
     * Remembers the current moment under the given name for the class timeline.
     *
     * @param name mark name
     */
    public static void mark(String name) {
        if (!ENABLED) {
            return;
        }
        MARKS.put(name, System.nanoTime());
    }

    /**
     * Remembers the current moment under the given name unless it is already set.
     *
     * @param name mark name
     */
    public static void markIfAbsent(String name) {
        if (!ENABLED) {
            return;
        }
        MARKS.putIfAbsent(name, System.nanoTime());
    }

    /**
     * Clears the timeline marks at the beginning of a test class.
     */
    public static void classStarted() {
        if (!ENABLED) {
            return;
        }
        MARKS.clear();
        mark("class.start");
    }

    /**
     * Logs the timeline of the current test class.
     */
    public static void classEnded() {
        if (!ENABLED) {
            return;
        }
        logSpan("startup.context+extensions", "class.before-all.end", "xml.read.start");
        logSpan("startup.before-first-case", "xml.read.end", "case.first.start");
        logSpan("teardown.context", "case.last.end", "class.after-all.start");
        logSpan("class.total", "class.start", "class.after-all.end");
    }

    /**
     * Logs the collected statistics.
     */
    public static void dump() {
        if (!ENABLED) {
            return;
        }
        List<Map.Entry<String, Stats>> entries = new ArrayList<>(STATS.entrySet());
        entries.sort(Comparator.comparingLong((Map.Entry<String, Stats> e) -> e.getValue().total())
                .reversed());
        for (Map.Entry<String, Stats> entry : entries) {
            Stats stats = entry.getValue();
            long count = stats.count();
            if (count == 0) {
                continue;
            }
            log.info("[timing] {} count={} total={}ms avg={}ms max={}ms", entry.getKey(), count,
                    format(stats.total()), format(stats.total() / (double) count), format(stats.max()));
        }
    }

    private static void logSpan(String name, String from, String to) {
        Long start = MARKS.get(from);
        Long end = MARKS.get(to);
        if (start == null || end == null) {
            return;
        }
        log.info("[timing] {} = {}ms", name, format(end - start));
    }

    private static String format(double nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1_000_000.0);
    }

    private static final class Stats {
        private final LongAdder count = new LongAdder();
        private final LongAdder total = new LongAdder();
        private final AtomicLong max = new AtomicLong();

        private void add(long nanos) {
            count.increment();
            total.add(nanos);
            max.accumulateAndGet(nanos, Math::max);
        }

        private long count() {
            return count.sum();
        }

        private long total() {
            return total.sum();
        }

        private long max() {
            return max.get();
        }
    }
}
