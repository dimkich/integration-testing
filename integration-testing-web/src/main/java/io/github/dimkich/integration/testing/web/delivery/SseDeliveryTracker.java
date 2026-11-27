package io.github.dimkich.integration.testing.web.delivery;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Delivery state of SSE subscriptions: the balance of recorded and received event ids.
 * <p>
 * The state is kept for the current subscription generation. A subscription registers itself and
 * receives the current generation; {@link #clearSse()} starts a new generation. Events recorded
 * without an open subscription are ignored, and events received by a stale generation are dropped.
 */
final class SseDeliveryTracker implements SseDelivery {
    private final DeliveryGate gate = new DeliveryGate();
    private final Map<String, Integer> balance = new LinkedHashMap<>();
    private long epoch;
    private int open;

    @Override
    public void recordSse(String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        synchronized (gate.monitor()) {
            if (open <= 0) {
                return;
            }
            balance.merge(id, 1, Integer::sum);
            gate.signal();
        }
    }

    /**
     * Marks an SSE event id as received by a subscription of the given generation.
     * <p>
     * The caller publishes the event to the test message queue before this call: the waiting loop
     * wakes up when the balance reaches zero, so an event is reported as received only after it is
     * visible to the test.
     *
     * @param id    event id
     * @param epoch subscription generation
     * @return {@code false} when the generation is stale and the event must be ignored
     */
    @Override
    public boolean sseReceived(String id, long epoch) {
        if (id == null || id.isEmpty()) {
            return true;
        }
        synchronized (gate.monitor()) {
            if (epoch != this.epoch) {
                return false;
            }
            balance.merge(id, -1, Integer::sum);
            gate.signal();
            return true;
        }
    }

    @Override
    public boolean isSseEpoch(long epoch) {
        synchronized (gate.monitor()) {
            return epoch == this.epoch;
        }
    }

    @Override
    public long sseOpened() {
        synchronized (gate.monitor()) {
            open++;
            return epoch;
        }
    }

    @Override
    public void sseClosed(long epoch) {
        synchronized (gate.monitor()) {
            if (epoch != this.epoch) {
                return;
            }
            if (open > 0) {
                open--;
            }
            if (open == 0) {
                balance.clear();
            }
            gate.signal();
        }
    }

    @Override
    public void awaitSse(long timeoutMs) {
        gate.await(timeoutMs, this::hasPending,
                () -> "SSE delivery timeout; not received events: " + pending(),
                "Interrupted while waiting for SSE events",
                () -> balance.values().removeIf(count -> count <= 0));
    }

    @Override
    public List<String> pendingSse() {
        synchronized (gate.monitor()) {
            return pending();
        }
    }

    @Override
    public void clearSse() {
        synchronized (gate.monitor()) {
            epoch++;
            open = 0;
            balance.clear();
            gate.signal();
        }
    }

    private List<String> pending() {
        List<String> pending = new ArrayList<>();
        balance.forEach((id, count) -> {
            if (count > 0) {
                pending.add(id);
            }
        });
        return pending;
    }

    private boolean hasPending() {
        for (int count : balance.values()) {
            if (count > 0) {
                return true;
            }
        }
        return false;
    }
}
