package io.github.dimkich.integration.testing.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Lifecycle manager of the Kafka sniffers: starts one sniffer per configured
 * connection on a dedicated daemon thread and stops them all when the Spring context
 * shuts down. Runs in the lowest lifecycle phase so sniffers are active before other
 * lifecycle beans start producing messages.
 */
@Slf4j
@RequiredArgsConstructor
public class KafkaSnifferManager implements SmartLifecycle {
    /** How long {@link #stop()} waits for the sniffer threads to close their consumers. */
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;

    private final List<KafkaSnifferConsumer> sniffers;
    private ExecutorService executor;
    private volatile boolean running = false;

    @Override
    public void start() {
        for (KafkaSnifferConsumer sniffer : sniffers) {
            sniffer.init();
        }
        executor = Executors.newFixedThreadPool(sniffers.size(), r -> {
            Thread t = new Thread(r, "kafka-sniffer");
            t.setDaemon(true);
            return t;
        });
        for (KafkaSnifferConsumer sniffer : sniffers) {
            executor.submit(sniffer::run);
        }
        this.running = true;
    }

    /**
     * Interrupts the sniffer threads and waits for them to close their consumers, so the
     * consumers are closed while the broker is still available.
     */
    @Override
    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    log.warn("Kafka sniffer threads did not stop within {} seconds",
                            SHUTDOWN_TIMEOUT_SECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while waiting for Kafka sniffer threads to stop");
            }
            executor = null;
        }
        this.running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MIN_VALUE;
    }
}
