package io.github.dimkich.integration.testing.execution;

import eu.ciechanowiec.sneakyfun.SneakyFunction;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread pool shared by the test phases that run work in parallel.
 * <p>
 * Container startup, wait-completion strategies and storage diffs have different widths: the
 * number of containers, strategies and storages are unrelated. The pool is therefore created
 * lazily and grows to the largest parallelism requested by a phase; it never shrinks until the
 * JUnit session closes. Every phase uses the same instance on purpose, so a test does not pay for
 * several independent thread pools. The container probe runs before Spring and uses the same
 * instance that is later exposed as a context bean.
 * <p>
 * Threads are daemons, so a forgotten pool cannot keep the JVM alive.
 */
@Slf4j
public class TestExecutionPool {

    private static final TestExecutionPool INSTANCE = new TestExecutionPool();

    private final AtomicInteger threadCounter = new AtomicInteger();

    private ExecutorService executor;
    private int capacity;

    /**
     * Returns the pool shared by every test phase.
     *
     * @return shared pool
     */
    public static TestExecutionPool instance() {
        return INSTANCE;
    }

    /**
     * Runs the action for every item on the shared pool and waits for all of them.
     * <p>
     * A single item runs inline on the calling thread: dispatching it to the pool only adds
     * thread handoff overhead. Larger phases submit all tasks together, so a phase runs with
     * the width of its item count. Every task is awaited, even when another one has already
     * failed, so no work is left running on the shared pool for the next test. The first failure
     * in item order is rethrown, and the later ones are attached to it as suppressed exceptions.
     * <p>
     * An interruption of the calling thread does not abandon the tasks: the method still awaits
     * every task to completion, restores the interrupt flag and rethrows the interruption along
     * with the task failures. This keeps the shared pool free of work from the previous test even
     * when the test thread is interrupted.
     *
     * @param items  tasks to run, one per item
     * @param action work to execute for an item
     * @param <T>    item type
     * @param <R>    result type
     * @return results in the same order as the items
     */
    public <T, R> List<R> invokeAll(List<T> items, SneakyFunction<T, R, Exception> action) {
        if (items.isEmpty()) {
            return new ArrayList<>();
        }
        if (items.size() == 1) {
            List<R> results = new ArrayList<>(1);
            results.add(applySingle(items.get(0), action));
            return results;
        }
        ExecutorService executor = executor(items.size());
        List<Future<R>> futures = new ArrayList<>(items.size());
        for (T item : items) {
            futures.add(executor.submit(() -> action.apply(item)));
        }
        List<R> results = new ArrayList<>(items.size());
        Throwable failure = null;
        boolean interrupted = false;
        for (Future<R> future : futures) {
            boolean done = false;
            while (!done) {
                try {
                    results.add(future.get());
                    done = true;
                } catch (ExecutionException e) {
                    failure = addFailure(failure, e.getCause() == null ? e : e.getCause());
                    done = true;
                } catch (InterruptedException e) {
                    if (!interrupted) {
                        interrupted = true;
                        failure = addFailure(failure, e);
                    }
                }
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        if (failure != null) {
            rethrow(failure);
        }
        return results;
    }

    /**
     * Returns the shared executor, capable of running at least {@code parallelism} tasks at the
     * same time.
     * <p>
     * The pool grows when a phase needs more threads than the previous phases did. A
     * {@link ThreadPoolExecutor} is grown by changing its maximum size first and its core size
     * second, so the executor never observes a core size larger than the maximum.
     *
     * @param parallelism required number of concurrent tasks
     * @return shared executor
     */
    private synchronized ExecutorService executor(int parallelism) {
        int target = Math.max(1, parallelism);
        if (target > capacity) {
            capacity = target;
            if (executor instanceof ThreadPoolExecutor pool) {
                log.debug("Growing test execution pool to {} threads.", capacity);
                pool.setMaximumPoolSize(capacity);
                pool.setCorePoolSize(capacity);
            }
        }
        if (executor == null || executor.isShutdown()) {
            executor = new ThreadPoolExecutor(capacity, capacity, 0L, TimeUnit.MILLISECONDS,
                    new LinkedBlockingQueue<>(), runnable -> {
                        Thread thread = new Thread(runnable,
                                "integration-testing-" + threadCounter.incrementAndGet());
                        thread.setDaemon(true);
                        return thread;
                    });
        }
        return executor;
    }

    @SneakyThrows
    private static <T, R> R applySingle(T item, SneakyFunction<T, R, Exception> action) {
        return action.apply(item);
    }

    /**
     * Keeps the first failure as the primary one and attaches a later failure to it.
     */
    private static Throwable addFailure(Throwable primary, Throwable next) {
        if (primary == null) {
            return next;
        }
        primary.addSuppressed(next);
        return primary;
    }

    /**
     * Rethrows the failure without declaring it: a task may throw a checked exception.
     */
    @SneakyThrows
    private static void rethrow(Throwable failure) {
        throw failure;
    }

    /**
     * Stops the shared pool when the JUnit session closes.
     * <p>
     * The pool outlives Spring contexts on purpose: one instance is reused by the container probe
     * and by every context phase. A context must not close it, otherwise a context cache eviction
     * could stop tasks of another context.
     */
    public synchronized void destroy() {
        ExecutorService pool = executor;
        executor = null;
        if (pool != null) {
            pool.shutdownNow();
        }
    }
}
