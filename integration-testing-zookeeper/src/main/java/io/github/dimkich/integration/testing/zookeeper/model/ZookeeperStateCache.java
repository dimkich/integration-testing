package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.Map;

/**
 * Cache of the managed snapshot and the policy that refreshes it.
 * <p>
 * A baseline is established before every test, because background writes between tests must not
 * be attributed to the next test. A successful full apply knows the state of the whole managed
 * subtree, so the baseline is taken from that applied state without a second read; an additive
 * apply computes the complete resulting snapshot from the known state and the changed entries.
 * <p>
 * When change tracking is available, the baseline and the diff are taken from the previous
 * snapshot while the tracker reports no changes. A changed tree is refreshed from the paths
 * reported by the watch with one batched read, without another {@code sync}, because the tracker
 * barrier already synchronized the connected server. A delete-only change is merged without
 * reading the data. A full read is only needed for the initial state, a lost or failed watch and
 * an inconsistent partial result.
 * <p>
 * The cache owns the decision what to read and how to merge it; the storage implements
 * {@link ZookeeperTreeSource} and {@link ZookeeperChangeSource} only.
 */
public final class ZookeeperStateCache {

    private final ZookeeperTreeSource trees;
    private final ZookeeperNodeSerde serde;
    private final ZookeeperChangeSource changes;
    private final ZookeeperBaseline baseline = new ZookeeperBaseline();

    /**
     * Creates a state cache.
     *
     * @param trees   managed tree source
     * @param serde   path-aware node serde
     * @param changes change source
     */
    public ZookeeperStateCache(ZookeeperTreeSource trees, ZookeeperNodeSerde serde,
                               ZookeeperChangeSource changes) {
        if (trees == null || serde == null || changes == null) {
            throw new IllegalArgumentException("A state cache requires sources and a serde");
        }
        this.trees = trees;
        this.serde = serde;
        this.changes = changes;
    }

    /**
     * Marks the beginning of a test.
     */
    public void beginTest() {
        baseline.beginTest();
    }

    /**
     * Marks the end of a test and drops an unused pending check.
     */
    public void endTest() {
        baseline.endTest();
    }

    /**
     * Returns whether no test is currently running.
     *
     * @return {@code false} between {@link #beginTest()} and {@link #endTest()}
     */
    public boolean isOutsideTest() {
        return baseline.isOutsideTest();
    }

    /**
     * Drops a prepared baseline that will not be consumed by the next snapshot.
     */
    public void discardPrepared() {
        baseline.discardPrepared();
    }

    /**
     * Accepts the complete snapshot produced by an apply or a clear.
     *
     * @param snapshot complete snapshot after the operation
     */
    public void acceptSnapshot(ZookeeperSnapshot snapshot) {
        baseline.accept(snapshot);
    }

    /**
     * Returns the current snapshot, refreshing the cached state when needed.
     *
     * @return sorted snapshot of logical nodes
     * @throws Exception when ZooKeeper reports a failure
     */
    public Map<String, Object> getCurrentSnapshot() throws Exception {
        ZookeeperSnapshot prepared = baseline.takePrepared();
        if (prepared != null) {
            return prepared.asMap();
        }
        ZookeeperChange change = baseline.takePending();
        if (change != null) {
            refresh(change.refresh());
            return requireCurrent().asMap();
        }
        return getCurrentState().asMap();
    }

    /**
     * Returns the current managed state, refreshing the cached snapshot when needed.
     *
     * @return complete current snapshot
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperSnapshot getCurrentState() throws Exception {
        if (baseline.current() == null) {
            changes.start();
            baseline.replace(new ZookeeperSnapshot(
                    trees.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED), serde));
            return baseline.current();
        }
        refresh(changes.check().refresh());
        return requireCurrent();
    }

    /**
     * Returns whether change tracking is enabled and its watch is working.
     *
     * @return {@code true} when own writes can be credited
     */
    public boolean isTrackingActive() {
        return changes.isActive();
    }

    /**
     * Credits the watch events of an executed plan.
     *
     * @param plan executed plan
     */
    public void creditOwnMutations(ZookeeperPlan plan) {
        if (plan == null || plan.isEmpty()) {
            return;
        }
        changes.credit(plan);
    }

    /**
     * Checks the tracker before a diff, so an unchanged tree does not need a snapshot rebuild.
     *
     * @return tracker check result
     */
    public ZookeeperChange checkForChanges() {
        return changes.check();
    }

    /**
     * Stores a tracker result that the next snapshot refresh must consume instead of checking the
     * tracker again.
     *
     * @param change tracker check result
     */
    public void useChange(ZookeeperChange change) {
        baseline.use(change);
    }

    /**
     * Drops the cached state after a failure, so the next call reads the server again.
     */
    public void invalidate() {
        baseline.invalidate();
    }

    private void refresh(ZookeeperRefresh refresh) throws Exception {
        switch (refresh.kind()) {
            case NONE -> {
                // The cached snapshot is still current.
            }
            case REMOVE -> removePaths(((ZookeeperRefresh.Remove) refresh).paths());
            case READ -> read((ZookeeperRefresh.Read) refresh);
        }
    }

    private void removePaths(ZookeeperPathSet paths) throws Exception {
        if (baseline.current() == null) {
            baseline.replace(readFull(ZookeeperReadMode.DRAINED));
            return;
        }
        baseline.replace(baseline.current().removeSubtrees(paths));
    }

    private void read(ZookeeperRefresh.Read read) throws Exception {
        if (baseline.current() == null) {
            if (read.coverage().isComplete()) {
                baseline.replace(new ZookeeperSnapshot(trees.read(read.coverage(), read.mode()), serde));
            } else {
                baseline.replace(readFull(ZookeeperReadMode.DRAINED));
            }
            return;
        }
        ZookeeperTree tree = trees.read(read.coverage(), read.mode());
        ZookeeperSnapshot merged = baseline.current().updatedBy(tree, serde);
        baseline.replace(merged != null ? merged : readFull(ZookeeperReadMode.DRAINED));
    }

    private ZookeeperSnapshot requireCurrent() throws Exception {
        if (baseline.current() == null) {
            changes.start();
            baseline.replace(readFull(ZookeeperReadMode.SYNCED));
        }
        return baseline.current();
    }

    private ZookeeperSnapshot readFull(ZookeeperReadMode mode) throws Exception {
        return new ZookeeperSnapshot(
                trees.read(new ZookeeperCoverage.Complete(), mode), serde);
    }
}
