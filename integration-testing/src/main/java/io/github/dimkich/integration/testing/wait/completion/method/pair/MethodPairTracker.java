package io.github.dimkich.integration.testing.wait.completion.method.pair;

import io.github.dimkich.integration.testing.expression.PointcutRegistry;
import lombok.Getter;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A specialized monitor that coordinates asynchronous task tracking through pairs
 * of method invocations (start and end).
 *
 * <p>Unlike standard method counting, this tracker supports scenarios where a task
 * starts in one method (e.g., sending a request) and completes in a different method
 * (e.g., receiving a response). It maps two distinct pointcut IDs to a single
 * {@link AtomicInteger} counter, effectively linking them as a logical pair.</p>
 *
 * <h3>Mechanism:</h3>
 * <ul>
 *   <li><b>Pair Registration:</b> Two pointcut IDs (start and end) are mapped to
 *       the same {@link AtomicInteger} instance via {@link #registerPair(int, int)}.</li>
 *   <li><b>Shared State:</b> Calling {@code startTask} increments the shared counter,
 *       while {@code endTask} decrements the <i>same</i> counter.</li>
 *   <li><b>Global Convergence:</b> The framework blocks until the <b>sum</b> of all
 *       active tasks across all registered shared counters reaches zero.</li>
 *   <li><b>Atomic Activity Window:</b> Counter transitions and the activity flag are
 *       guarded by one monitor, so activity reported before the wait is not lost.</li>
 * </ul>
 *
 * @see MethodPairEnterAdvice
 * @see MethodPairExitAdvice
 * @see MethodPairWaitCompletion
 */
public class MethodPairTracker {
    private static final Logger log = Logger.getLogger(MethodPairTracker.class.getName());

    /**
     * Map linking pointcut IDs to their respective shared counters.
     * Multiple IDs (start/end) point to the same {@link AtomicInteger} instance.
     */
    private static final Map<Integer, AtomicInteger> counters = new ConcurrentHashMap<>();

    private static final Object lock = new Object();

    /**
     * Flag indicating whether any activity was recorded by any registered
     * method pair since the last reset.
     */
    @Getter
    private static volatile boolean anyActivity;

    /**
     * Links two pointcut IDs into a single logical pair sharing the same atomic counter.
     *
     * @param startId the ID of the pointcut that marks the task beginning (increments counter).
     * @param endId   the ID of the pointcut that marks the task completion (decrements counter).
     */
    public static void registerPair(int startId, int endId) {
        AtomicInteger sharedCounter = new AtomicInteger(0);
        counters.put(startId, sharedCounter);
        counters.put(endId, sharedCounter);
    }

    /**
     * Removes all registered pointcut pairs and their associated counters.
     * <p>This effectively clears the instrumentation rules from the tracker's memory.</p>
     */
    public static void clear() {
        synchronized (lock) {
            counters.clear();
            anyActivity = false;
        }
    }

    /**
     * Opens a new activity window: clears the activity flag and reports activity straight
     * away if paired tasks are already in flight.
     *
     * <p>Keeps the registration of pointcut pairs and their counters intact. The counters are
     * deliberately kept: a chain that started before this call must still be awaited by the
     * current window. Zeroing a counter would let the end of an old chain decrement a counter
     * that already belongs to a new chain, so the wait could pass while the new chain is still
     * running. Keeping the counters makes the wait engage until every in-flight chain finishes,
     * and the {@code true} flag forces one extra stabilization step to re-check the system
     * after they are done.</p>
     */
    public static void reset() {
        synchronized (lock) {
            anyActivity = getActiveTasks() > 0;
        }
    }

    /**
     * Calculates the total number of currently active tasks across all
     * unique registered counters.
     *
     * @return the total count of in-flight paired tasks.
     */
    public static int getActiveTasks() {
        return counters.values().stream()
                .distinct()
                .mapToInt(AtomicInteger::get)
                .sum();
    }

    /**
     * Increments the shared counter associated with the given pointcut ID.
     *
     * <p>Invoked by {@link MethodPairEnterAdvice}. If the pointcut's 'when' condition
     * is satisfied, the associated shared counter is incremented and the activity
     * flag is set to {@code true} under the monitor.</p>
     *
     * @param pointcutId the unique ID used to fetch settings and the shared counter.
     * @param obj        the target object instance.
     * @param method     the method being executed (for logging).
     * @param args       arguments passed to the method.
     */
    public static void startTask(int pointcutId, Object obj, Method method, Object[] args) {
        if (PointcutRegistry.get(pointcutId).checkWhen(obj, args)) {
            AtomicInteger counter = counters.get(pointcutId);
            if (counter != null) {
                int active;
                synchronized (lock) {
                    active = counter.incrementAndGet();
                    anyActivity = true;
                }
                log.log(Level.FINE, "Active: {0}: Started: {1}", new Object[]{active, method});
            }
        }
    }

    /**
     * Decrements the shared counter associated with the given pointcut ID.
     *
     * <p>Invoked by {@link MethodPairExitAdvice}. If the total number of active tasks
     * across all pairs drops to zero, it notifies any threads blocked in
     * {@link #awaitAndCheckActivity(long)}.</p>
     *
     * @param pointcutId the unique ID for pointcut settings and counter lookup.
     * @param obj        the target object instance.
     * @param method     the method that finished execution.
     * @param args       method arguments.
     */
    public static void endTask(int pointcutId, Object obj, Method method, Object[] args) {
        if (PointcutRegistry.get(pointcutId).checkWhen(obj, args)) {
            AtomicInteger counter = counters.get(pointcutId);
            if (counter != null) {
                boolean completed = false;
                synchronized (lock) {
                    if (counter.get() > 0) {
                        counter.decrementAndGet();
                        completed = true;
                        if (getActiveTasks() == 0) {
                            lock.notifyAll();
                        }
                    }
                }
                if (completed) {
                    log.log(Level.FINE, "Active: {0}: Ended: {1}",
                            new Object[]{getActiveTasks(), method});
                }
            }
        }
    }

    /**
     * Blocks the calling thread until the total number of active paired tasks reaches zero,
     * then atomically takes the activity accumulated since {@link #reset()} or the previous
     * call.
     *
     * @param timeoutMs maximum time to wait, in milliseconds
     * @return {@code true} if at least one paired chain was started during the window
     * @throws InterruptedException if the thread is interrupted while waiting.
     * @throws IllegalStateException if pairs do not balance within the given timeout.
     */
    public static boolean awaitAndCheckActivity(long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        synchronized (lock) {
            while (getActiveTasks() > 0) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    throw new IllegalStateException("Timed out waiting for method pairs after " + timeoutMs
                            + " ms, " + getActiveTasks() + " active task(s). Check that start/end pointcuts "
                            + "and their when conditions are balanced");
                }
                lock.wait(Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
            }
            boolean activity = anyActivity;
            anyActivity = false;
            log.log(Level.FINE, "WaitCompletion, active: {0}, activity: {1}",
                    new Object[]{getActiveTasks(), activity});
            return activity;
        }
    }
}
