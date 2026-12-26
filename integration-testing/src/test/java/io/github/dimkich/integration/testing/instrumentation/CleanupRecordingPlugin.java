package io.github.dimkich.integration.testing.instrumentation;

import lombok.Getter;

/**
 * Instrumentation plugin that records its {@link #cleanup()} call for {@link CleanupTargetIT}.
 * <p>
 * Registered after {@link CleanupFailingPlugin}, so the flag proves that a failed cleanup does
 * not stop the remaining plugins from being cleaned up.
 */
public class CleanupRecordingPlugin implements InstrumentationPlugin {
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
    }
}
