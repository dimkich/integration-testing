package io.github.dimkich.integration.testing.web.delivery;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Monitor shared by the delivery trackers. It signals state changes and blocks the wait-completion
 * loop until the pending state is resolved or the timeout expires.
 * <p>
 * Trackers guard their state with {@link #monitor()}, so a state change and a wake-up cannot be
 * reordered: every mutation happens under the same monitor the waiting thread is parked on.
 */
final class DeliveryGate {
    private final Object monitor = new Object();
    private int waiters;

    /**
     * Returns the monitor that guards the tracker state.
     *
     * @return monitor shared by the tracker and the gate
     */
    Object monitor() {
        return monitor;
    }

    /**
     * Wakes up every waiting thread after a state change. Must be called while holding
     * {@link #monitor()}.
     */
    void signal() {
        if (waiters > 0) {
            monitor.notifyAll();
        }
    }

    /**
     * Waits until the pending state is resolved.
     *
     * @param timeoutMs          maximum wait in milliseconds
     * @param pending            checks whether the tracker still has something to deliver
     * @param timeoutMessage     builds the timeout diagnostic
     * @param interruptedMessage message of the exception thrown when the wait is interrupted
     * @param afterWait          action performed under the monitor when the pending state is resolved
     * @throws IllegalStateException when the timeout is exceeded or the wait is interrupted
     */
    void await(long timeoutMs, BooleanSupplier pending, Supplier<String> timeoutMessage,
               String interruptedMessage, Runnable afterWait) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        synchronized (monitor) {
            waiters++;
            try {
                while (pending.getAsBoolean()) {
                    long left = deadline - System.nanoTime();
                    if (left <= 0) {
                        throw new IllegalStateException(timeoutMessage.get());
                    }
                    waitFor(left, interruptedMessage);
                }
                afterWait.run();
            } finally {
                waiters--;
            }
        }
    }

    private void waitFor(long nanos, String interruptedMessage) {
        try {
            monitor.wait(Math.max(1L, nanos / 1_000_000L));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interruptedMessage, e);
        }
    }
}
