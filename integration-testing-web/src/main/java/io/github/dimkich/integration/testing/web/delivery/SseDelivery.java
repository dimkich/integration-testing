package io.github.dimkich.integration.testing.web.delivery;

import java.util.List;

/**
 * Delivery state of SSE subscriptions used by the test client and wait-completion.
 * <p>
 * Instrumentation hooks reach the same state through the static {@link WebDelivery} facade, which
 * exists because hooks run outside the Spring test context. Runtime collaborators depend on this
 * interface instead.
 */
public interface SseDelivery {

    /**
     * Records the id of an SSE event written by the system under test.
     *
     * @param id event id
     */
    void recordSse(String id);

    /**
     * Marks an SSE event id as received by a subscription of the given generation.
     *
     * @param id    event id
     * @param epoch subscription generation
     * @return {@code false} when the event belongs to a stale generation
     */
    boolean sseReceived(String id, long epoch);

    /**
     * Checks whether an SSE subscription generation is still current.
     *
     * @param epoch subscription generation
     * @return {@code true} when events of this generation may still be published
     */
    boolean isSseEpoch(long epoch);

    /**
     * Registers an open SSE subscription.
     *
     * @return current subscription generation
     */
    long sseOpened();

    /**
     * Unregisters an SSE subscription.
     *
     * @param epoch subscription generation returned by {@link #sseOpened()}
     */
    void sseClosed(long epoch);

    /**
     * Waits until every recorded SSE event id is received.
     *
     * @param timeoutMs maximum wait in milliseconds
     */
    void awaitSse(long timeoutMs);

    /**
     * Returns the SSE ids that have been recorded but not received yet.
     *
     * @return pending event ids
     */
    List<String> pendingSse();

    /**
     * Clears SSE delivery state and starts a new subscription generation.
     */
    void clearSse();
}
