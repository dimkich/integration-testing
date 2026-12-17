package io.github.dimkich.integration.testing.kafka.inflight.agent;

import io.github.dimkich.integration.testing.kafka.inflight.ledger.InFlightLedger;
import net.bytebuddy.asm.Advice;

/**
 * Fired when any {@code KafkaConsumer.close(...)} overload completes.
 *
 * <p>In Kafka 4.x {@code close()}, {@code close(Duration)} and
 * {@code close(CloseOptions)} each call {@code ConsumerDelegate} directly, so
 * every overload must be instrumented to keep the per-group active-consumer
 * count in sync with reality. The advice runs on exit, after rebalance
 * callbacks triggered by the shutdown, so a late revocation cannot outlive
 * the close before the consumer is removed from the ledger.
 *
 * <p>{@link InFlightLedger#handleConsumerClose} makes the accounting idempotent
 * when an overload delegates to another or the application repeats the call:
 * the first transition deactivates the consumer and decrements the group count,
 * any subsequent transition is a no-op.
 *
 * <p>See {@code KafkaInFlightAgent#configureBuilder} for the matching rationale.
 */
public class KafkaConsumerCloseAdvice {

    /**
     * Exit advice method inlined by Byte Buddy.
     *
     * @param consumer the closed consumer
     * @param t the exception thrown by close, or {@code null} on success
     */
    @SuppressWarnings("unused")
    @Advice.OnMethodExit(onThrowable = Throwable.class)
    public static void onClose(
            @Advice.This Object consumer,
            @Advice.Thrown Throwable t) {
        InFlightLedger.handleConsumerClose(consumer);
    }
}
