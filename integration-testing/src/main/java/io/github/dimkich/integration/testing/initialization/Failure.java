package io.github.dimkich.integration.testing.initialization;

import eu.ciechanowiec.sneakyfun.SneakyRunnable;
import lombok.SneakyThrows;

/**
 * Accumulates failures of a sequence of cleanup actions.
 * <p>
 * Every action is executed even when a previous one failed. The first failure becomes the
 * primary one: it is rethrown by {@link #throwIfFailed()}, and all subsequent failures are
 * attached to it as suppressed exceptions. This keeps the original cause visible while
 * allowing the remaining cleanup steps to run.
 */
public class Failure {
    private Exception failure;

    /**
     * Executes the action and remembers its failure instead of propagating it.
     *
     * @param action action to execute
     */
    public void run(SneakyRunnable<?> action) {
        try {
            action.run();
        } catch (Exception e) {
            if (failure == null) {
                failure = e;
            } else {
                failure.addSuppressed(e);
            }
        }
    }

    /**
     * Rethrows the first collected failure, if any.
     */
    @SneakyThrows
    public void throwIfFailed() {
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Runs a cleanup action and attaches its failure to the primary one as a suppressed exception.
     * <p>
     * Unlike {@link #run(SneakyRunnable)}, this method is used when the primary failure is already
     * being propagated and a failed cleanup must not mask it.
     *
     * @param primary the failure being propagated
     * @param cleanup cleanup action
     */
    public static void suppress(Throwable primary, SneakyRunnable<?> cleanup) {
        try {
            cleanup.run();
        } catch (Throwable t) {
            primary.addSuppressed(t);
        }
    }

    /**
     * Combines a primary failure with a subsequent one, attaching the latter as suppressed.
     *
     * @param primary the first failure, may be {@code null}
     * @param next    the following failure
     * @return the primary failure, or {@code next} when there was no primary one
     */
    public static Throwable combine(Throwable primary, Throwable next) {
        if (primary == null) {
            return next;
        }
        primary.addSuppressed(next);
        return primary;
    }

    /**
     * Rethrows the accumulated failure preserving its checked or unchecked type.
     *
     * @param failure failure to rethrow, may be {@code null}
     */
    @SneakyThrows
    public static void rethrow(Throwable failure) {
        if (failure != null) {
            throw failure;
        }
    }
}
