package io.github.dimkich.integration.testing.wait.completion;

import io.github.dimkich.integration.testing.execution.TestExecutionPool;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * Coordinates a fixed-point stabilization loop over all registered {@link WaitCompletion}
 * subsystems.
 * <p>
 * Every step invokes {@link WaitCompletion#awaitAndCheckActivity()} on all tasks strictly in
 * parallel, so the duration of a step is the slowest subsystem rather than the sum. When all
 * tasks finish, the coordinator collects their activity flags: if any task performed work, a
 * cascade may still be in progress (for example, a Kafka consumer wrote to Redis), and the
 * whole set is awaited again. The loop ends only when every subsystem reports absolute rest.
 * <p>
 * The pool is shared with the storage diff phase and grows to the widest phase on demand, so a
 * task that polls or waits synchronously does not have to share its thread with another task.
 * When a step fails, the remaining tasks of the same step are still awaited, so no work is left
 * running on the shared pool for the next test. The first failure is rethrown to the test thread,
 * and the later ones are attached to it as suppressed exceptions.
 */
@Slf4j
@Getter
public class WaitCompletionList {

    /**
     * Wait-completion tasks that should be started and awaited together.
     */
    private final List<WaitCompletion> tasks;

    /**
     * Shared pool of the test phases.
     */
    private final TestExecutionPool pool;

    public WaitCompletionList(List<WaitCompletion> tasks, TestExecutionPool pool) {
        this.tasks = tasks;
        this.pool = pool;
    }

    /**
     * Starts all configured wait-completion tasks.
     * <p>
     * This is typically called before {@link #waitCompletion()} to reset activity flags and
     * accumulated errors.
     */
    public void start() {
        tasks.forEach(WaitCompletion::start);
    }

    /**
     * Blocks until all {@link WaitCompletion} tasks have completed and no task has reported
     * new activity in the last step.
     * <p>
     * Each step dispatches {@link WaitCompletion#awaitAndCheckActivity()} to the pool in
     * parallel and joins all results. If any task reports activity, another step is run.
     * When any task fails, the remaining tasks of the step are awaited before the failure is
     * propagated, so the shared pool has no work left from a failed test.
     */
    public void waitCompletion() {
        waitCompletion(null);
    }

    /**
     * Blocks until all tasks have completed and no task has reported new activity, writing
     * the duration of each task to the detailed timing phase {@code phasePrefix.<strategy>}
     * when timing collection is enabled.
     *
     * @param phasePrefix timing phase prefix, or {@code null} to skip per-strategy timings
     */
    public void waitCompletion(String phasePrefix) {
        while (true) {
            log.debug("Waiting for completion of tasks.");
            List<Boolean> activity = pool.invokeAll(tasks, task -> await(task, phasePrefix));
            if (activity.stream().noneMatch(Boolean::booleanValue)) {
                log.debug("All tasks completed.");
                return;
            }
        }
    }

    private static boolean await(WaitCompletion task, String phasePrefix) {
        if (phasePrefix == null) {
            return task.awaitAndCheckActivity();
        }
        if (TestTimings.isEnabled()) {
            long start = TestTimings.start();
            try {
                return task.awaitAndCheckActivity();
            } finally {
                TestTimings.stop(phasePrefix + "." + TestTimings.componentName(task), start);
            }
        }
        return task.awaitAndCheckActivity();
    }
}
