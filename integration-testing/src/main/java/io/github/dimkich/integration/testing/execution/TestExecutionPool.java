package io.github.dimkich.integration.testing.execution;

import eu.ciechanowiec.sneakyfun.SneakyFunction;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;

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
 * Wait-completion strategies and storage diffs have different widths: the number of strategies
 * and the number of storages are unrelated. The pool is therefore created lazily and grows to the
 * largest parallelism requested by a phase; it never shrinks until the context is closed. Both
 * phases use the same pool on purpose, so a test does not pay for two independent thread pools.
 * <p>
 * Threads are daemons, so a forgotten pool cannot keep the JVM alive.
 */
@Slf4j
public class TestExecutionPool implements DisposableBean {
    private final AtomicInteger threadCounter = new AtomicInteger();

    private ExecutorService executor;
    private int capacity;

    /**
     * Runs the action for every item on the shared pool and waits for all of them.
     * <p>
     * All tasks are submitted together, so a phase runs with the width of its item count. The
     * method always dispatches to the pool, even for a single item: a test phase never runs on
     * the test thread by accident. Every task is awaited, even when another one has already
     * failed, so no work is left running on the shared pool for the next test. The first failure
     * in item order is rethrown, and the later ones are attached to it as suppressed exceptions.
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
        ExecutorService executor = executor(items.size());
        List<Future<R>> futures = new ArrayList<>(items.size());
        for (T item : items) {
            futures.add(executor.submit(() -> action.apply(item)));
        }
        List<R> results = new ArrayList<>(items.size());
        Throwable failure = null;
        for (Future<R> future : futures) {
            try {
                results.add(future.get());
            } catch (ExecutionException e) {
                failure = addFailure(failure, e.getCause() == null ? e : e.getCause());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                failure = addFailure(failure, e);
            }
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
     * Stops the shared pool when the Spring context is closed.
     */
    @Override
    public synchronized void destroy() {
        ExecutorService pool = executor;
        executor = null;
        if (pool != null) {
            pool.shutdownNow();
        }
    }
}
