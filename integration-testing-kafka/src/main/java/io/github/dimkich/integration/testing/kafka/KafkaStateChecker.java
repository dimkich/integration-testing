package io.github.dimkich.integration.testing.kafka;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Provides the Kafka state awaited by {@code KafkaWaitCompletion}: whether messages
 * produced to Kafka still have to be consumed and whether the consumer groups of the
 * system under test are ready.
 *
 * <p>Two implementations exist: the Admin API one asks the broker
 * ({@code KafkaAdminRepository}), the in-flight ledger one derives the same state from
 * instrumented clients in memory ({@code InFlightLedgerScope}). The wait completion
 * code uses the interface only, so both modes share one code path.</p>
 */
public interface KafkaStateChecker {
    /**
     * Resets previously accumulated state before a new wait cycle.
     */
    default void reset() {
    }

    /**
     * Atomically takes the activity observed by the checker since {@link #reset()} or the
     * previous call: produced messages, commits and acknowledged offsets for the in-flight
     * ledger, or broker offset growth for the Admin API.
     *
     * @return {@code true} if any message or commit passed through the cluster
     */
    default boolean takeActivity() {
        return false;
    }

    /**
     * Computes the current lag state.
     *
     * @return the lag state together with the partitions examined
     */
    LagCheckResult checkLag();

    /**
     * Returns a monotonically increasing version of the checker state. A change of the
     * version means that the next {@link #checkLag()} or readiness check may return a
     * different result. Polling checkers keep the default constant version.
     *
     * @return the current state version
     */
    default long getStateVersion() {
        return 0L;
    }

    /**
     * Returns whether {@link #awaitStateChange(long, long)} wakes up on state changes
     * instead of only waiting for the timeout to elapse.
     *
     * @return {@code true} when state changes are signaled
     */
    default boolean isStateChangeSignaled() {
        return false;
    }

    /**
     * Blocks until the checker state differs from the given version or the timeout
     * elapses. Polling implementations simply sleep for the timeout, which the caller
     * uses as the polling interval.
     *
     * @param version      version observed before the state was checked
     * @param timeoutNanos maximum wait in nanoseconds
     * @throws InterruptedException if the waiting thread is interrupted
     */
    default void awaitStateChange(long version, long timeoutNanos) throws InterruptedException {
        TimeUnit.NANOSECONDS.sleep(timeoutNanos);
    }

    /**
     * Returns a human-readable description of the current checker state, used in logs
     * and timeout messages.
     *
     * @return the description
     */
    String describe();

    /**
     * Returns whether every expected consumer group is ready to consume: the group
     * exists, has active consumers and all of them have partitions assigned.
     *
     * @param expectedGroups consumer groups that must be ready; an empty set is
     *                       always ready
     * @return {@code true} when every expected group is ready
     */
    boolean areExpectedGroupsReady(Set<String> expectedGroups);

    /**
     * Returns whether all known consumer groups are stable and every expected group
     * is present. A missing expected group makes the result {@code false}.
     *
     * @param expectedGroups consumer groups that must exist
     * @return {@code true} when all known groups are stable and all expected groups
     *         are present
     */
    boolean areAllConsumerGroupsStable(Set<String> expectedGroups);

    /**
     * Returns a comma-separated readiness report of the expected groups, used in logs
     * and timeout messages.
     *
     * @param expectedGroups consumer groups to describe
     * @return the description; {@code none} for an empty set
     */
    String describeExpectedGroups(Set<String> expectedGroups);

    /**
     * Returns a comma-separated list of the known consumer group states, used in log
     * messages.
     *
     * @return the description
     */
    String describeGroupStates();
}
