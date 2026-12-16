package io.github.dimkich.integration.testing.kafka;

import io.github.dimkich.integration.testing.kafka.config.ConnectionProperties;
import io.github.dimkich.integration.testing.kafka.config.KafkaProperties;
import io.github.dimkich.integration.testing.wait.completion.WaitCompletion;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * {@link WaitCompletion} implementation for Kafka: waits until the sniffer and all
 * live consumer groups have caught up (no lag remains), so all outbound and inbound
 * messages are captured before assertions run.
 *
 * <p>{@link #start()} only resets the tracking state and never blocks. Consumer groups
 * listed in {@code integration.testing.kafka.connections.<name>.expected-groups} are
 * awaited in {@link #awaitAndCheckActivity()}: it first waits up to
 * {@code startup-stabilization-timeout-seconds} for the sniffer assignment and for the
 * expected groups to become ready and all known groups stable (covering SUT consumers
 * that start asynchronously, possibly triggered by test initialization), and only then
 * waits up to {@code lag-polling-timeout-ms} for the lag to drain. An empty group
 * listing alone is not treated as "nothing to wait for".
 *
 * <p>The activity sensor combines two sources: lag observed by the checker (the in-flight
 * ledger or the Admin API) and the checker's own accumulated activity (intercepted sends,
 * commits and broker offset growth). The latter is taken atomically at the end of the step,
 * so a message that was fully processed before the wait still makes the coordinator run
 * another stabilization step.
 *
 * <p>When the checker signals state changes (the in-flight ledger), the lag wait blocks
 * until the next change instead of polling with a short sleep; polling checkers (the
 * Admin API) still wait for {@code lag-polling-interval-ms} between checks.
 */
@Slf4j
@RequiredArgsConstructor
public class KafkaWaitCompletion implements WaitCompletion {
    private final KafkaSnifferConsumer sniffer;
    private final KafkaStateChecker stateChecker;
    private final KafkaProperties kafkaProperties;

    @Override
    public void start() {
        sniffer.setLastException(null);
        stateChecker.reset();
    }

    @Override
    @SneakyThrows
    public boolean awaitAndCheckActivity() {
        long readinessDeadlineNanos = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(kafkaProperties.getStartupStabilizationTimeoutSeconds());
        long lagDeadlineNanos = 0;
        boolean lagObserved = false;
        Set<String> expectedGroups = expectedGroups();
        long pollingIntervalNanos = TimeUnit.MILLISECONDS.toNanos(kafkaProperties.getLagPollingIntervalMs());
        long readinessRecheckNanos = TimeUnit.MILLISECONDS.toNanos(
                Math.max(kafkaProperties.getReadinessPollingIntervalMs(), kafkaProperties.getLagPollingIntervalMs()));
        boolean stateChangeSignaled = stateChecker.isStateChangeSignaled();
        long nextReadinessCheckNanos = 0;
        boolean snifferReady;
        boolean sutReady = false;

        while (true) {
            long changeVersion = stateChecker.getStateVersion();
            Exception snifferError = sniffer.getLastException();
            if (snifferError != null) {
                throw snifferError;
            }

            LagCheckResult result = stateChecker.checkLag();

            snifferReady = sniffer.getAssignment().containsAll(result.getPartitions());
            if (!snifferReady) {
                sniffer.signalMetadataNeedsRefresh();
            }

            long nowNanos = System.nanoTime();
            if (!sutReady && nowNanos >= nextReadinessCheckNanos) {
                sutReady = stateChecker.areExpectedGroupsReady(expectedGroups)
                        && (expectedGroups.isEmpty() || stateChecker.areAllConsumerGroupsStable(expectedGroups));
                nextReadinessCheckNanos = nowNanos + readinessRecheckNanos;
            }

            if (!snifferReady || !sutReady) {
                if (nowNanos >= readinessDeadlineNanos) {
                    break;
                }
                if (log.isTraceEnabled()) {
                    log.trace("WaitCompletion: not ready yet. sniffer assigned: {}, expected groups ready: {}",
                            sniffer.getAssignment().size(), sutReady);
                }
                stateChecker.awaitStateChange(changeVersion,
                        Math.min(pollingIntervalNanos, readinessDeadlineNanos - nowNanos));
                continue;
            }

            if (lagDeadlineNanos == 0) {
                lagDeadlineNanos = nowNanos + TimeUnit.MILLISECONDS.toNanos(kafkaProperties.getLagPollingTimeoutMs());
            }

            if (!result.isHasLag()) {
                if (log.isTraceEnabled()) {
                    log.trace("WaitCompletion: no lag. {}", stateChecker.describe());
                }
                return lagObserved || stateChecker.takeActivity();
            }
            lagObserved = true;

            if (nowNanos >= lagDeadlineNanos) {
                break;
            }

            long remainingLagNanos = lagDeadlineNanos - nowNanos;
            long waitNanos;
            if (stateChangeSignaled) {
                // State changes wake the wait immediately; the periodic recheck bounds
                // unsignaled events such as a sniffer error or an assignment update.
                waitNanos = Math.min(remainingLagNanos, readinessRecheckNanos);
            } else {
                waitNanos = Math.min(remainingLagNanos, pollingIntervalNanos);
            }
            stateChecker.awaitStateChange(changeVersion, waitNanos);
        }
        Exception snifferError = sniffer.getLastException();
        if (snifferError != null) {
            throw new RuntimeException("Sniffer error on " + sniffer.getConnectionNames(), snifferError);
        }
        List<String> problems = new ArrayList<>();
        if (!snifferReady) {
            problems.add("sniffer is not assigned to all partitions, assigned: " + sniffer.getAssignment());
        }
        if (!sutReady && !expectedGroups.isEmpty()) {
            problems.add("expected consumer groups are not ready: "
                    + stateChecker.describeExpectedGroups(expectedGroups)
                    + ", groups: " + stateChecker.describeGroupStates());
        }
        if (problems.isEmpty()) {
            throw new RuntimeException("Kafka wait completion timeout. Unprocessed messages remaining on broker.");
        }
        throw new RuntimeException("Kafka wait completion timeout. " + String.join("; ", problems) + ".");
    }

    /**
     * Returns the union of {@code expected-groups} configured for all connections
     * served by this wait completion. Connections sharing one cluster contribute
     * their groups to the same set.
     *
     * @return the expected consumer groups, empty when none are configured
     */
    private Set<String> expectedGroups() {
        Set<String> groups = new LinkedHashSet<>();
        for (String connectionName : sniffer.getConnectionNames()) {
            ConnectionProperties connection = kafkaProperties.getConnection(connectionName);
            if (connection.getExpectedGroups() != null) {
                groups.addAll(connection.getExpectedGroups());
            }
        }
        return groups;
    }
}
