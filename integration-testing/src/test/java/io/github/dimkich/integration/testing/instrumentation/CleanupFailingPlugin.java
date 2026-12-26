package io.github.dimkich.integration.testing.instrumentation;

import lombok.Getter;

/**
 * Instrumentation plugin that fails in {@link #cleanup()} for {@link CleanupTargetIT}.
 * <p>
 * Used by {@link InstrumentationCleanupTest} to verify that a cleanup failure is not swallowed
 * and does not prevent the remaining plugins from being cleaned up.
 */
public class CleanupFailingPlugin implements InstrumentationPlugin {
    private static final String FAILURE_MESSAGE = "cleanup boom";
    @Getter
    private static volatile boolean cleaned;

    static void reset() {
        cleaned = false;
    }

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return testClass == CleanupTargetIT.class;
    }

    @Override
    public void cleanup() {
        cleaned = true;
        throw new IllegalStateException(FAILURE_MESSAGE);
    }
}
