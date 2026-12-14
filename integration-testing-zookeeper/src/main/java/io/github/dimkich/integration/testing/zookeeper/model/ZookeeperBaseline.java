package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Baseline state of the managed subtree cache.
 * <p>
 * The baseline knows which snapshot is current, which snapshot was prepared by an apply outside a
 * test, and which change still has to be consumed. A prepared snapshot is used at the next test
 * start; an apply inside a test must be refreshed again before the diff. The state is pure: it
 * contains no client, no reader and no synchronization.
 * <p>
 * A snapshot can become the baseline only when it covers the whole managed subtree. A partial
 * snapshot invalidates the baseline instead of silently hiding the unknown part.
 */
public final class ZookeeperBaseline {

    private ZookeeperSnapshot current;
    private ZookeeperSnapshot prepared;
    private ZookeeperChange pendingChange;
    private boolean testInProgress;

    /**
     * Marks the beginning of a test.
     */
    public void beginTest() {
        testInProgress = true;
    }

    /**
     * Marks the end of a test and drops an unused pending change.
     */
    public void endTest() {
        testInProgress = false;
        pendingChange = null;
    }

    /**
     * Returns whether no test is currently running.
     *
     * @return {@code false} between {@link #beginTest()} and {@link #endTest()}
     */
    public boolean isOutsideTest() {
        return !testInProgress;
    }

    /**
     * Drops a prepared snapshot that will not be consumed by the next snapshot.
     */
    public void discardPrepared() {
        prepared = null;
    }

    /**
     * Accepts the snapshot produced by an apply or a clear.
     *
     * @param snapshot complete snapshot after the operation, or {@code null} when no snapshot is
     *                 known
     * @return {@code true} when the snapshot became the baseline
     */
    public boolean accept(ZookeeperSnapshot snapshot) {
        if (snapshot == null || !snapshot.isComplete()) {
            invalidate();
            return false;
        }
        current = snapshot;
        prepared = testInProgress ? null : current;
        return true;
    }

    /**
     * Takes the prepared baseline that is waiting for the next snapshot.
     *
     * @return prepared snapshot, or {@code null} when nothing was prepared
     */
    public ZookeeperSnapshot takePrepared() {
        if (prepared == null) {
            return null;
        }
        ZookeeperSnapshot ready = prepared;
        prepared = null;
        current = ready;
        return ready;
    }

    /**
     * Returns the current snapshot.
     *
     * @return current snapshot, or {@code null} when the baseline is invalid
     */
    public ZookeeperSnapshot current() {
        return current;
    }

    /**
     * Replaces the current snapshot after a refresh.
     *
     * @param snapshot complete refreshed snapshot
     */
    public void replace(ZookeeperSnapshot snapshot) {
        if (snapshot == null || !snapshot.isComplete()) {
            throw new IllegalArgumentException("A baseline replacement must be complete");
        }
        current = snapshot;
    }

    /**
     * Takes the change that the next snapshot refresh must consume.
     *
     * @return pending change, or {@code null} when no change is pending
     */
    public ZookeeperChange takePending() {
        ZookeeperChange change = pendingChange;
        pendingChange = null;
        return change;
    }

    /**
     * Stores a change that the next snapshot refresh must consume.
     *
     * @param change change result
     */
    public void use(ZookeeperChange change) {
        if (change == null) {
            throw new IllegalArgumentException("A baseline change must not be null");
        }
        pendingChange = change;
    }

    /**
     * Drops the cached state after a failure, so the next call reads the server again.
     */
    public void invalidate() {
        current = null;
        prepared = null;
        pendingChange = null;
    }
}
