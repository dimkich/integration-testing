package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
import org.springframework.core.Ordered;

/**
 * An ordered initialization step performed before entering a test element.
 */
public interface InitializationStep extends Ordered {
    /**
     * Performs the step before entering the given test element.
     *
     * @param test test element being entered
     */
    void before(Test test);

    /**
     * Performs the step when leaving the given test element.
     * Failures are reported to the shared collector, so all remaining after steps still run.
     *
     * @param test     test element being left
     * @param failures shared failure collector of the after phase
     */
    default void after(Test test, Failure failures) {
    }
}
