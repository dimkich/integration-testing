package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.initialization.key.value.KeyValueStorageInit;
import io.github.dimkich.integration.testing.storage.SnapshotTestDataStorage;
import io.github.dimkich.integration.testing.storage.diff.ObjectsDifference;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyResult;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChange;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperStateCache;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Snapshot {@link KeyValueDataStorage} of one ZooKeeper connection.
 * <p>
 * The storage accepts the complete snapshot produced by an apply or a clear as the next baseline,
 * so a repeated operation does not read the server again. The cached snapshot and the refresh
 * policy live in {@link ZookeeperStateCache}; the storage only adapts the framework lifecycle to
 * it and computes the diff.
 * <p>
 * When change tracking is available, the baseline and the diff are taken from the previous
 * snapshot while the tracker reports no changes. A deleted subtree is written as one
 * {@code delete} of its topmost node by default: the descendants are implied by their parent.
 * Set {@code collapse-deleted-subtrees: false} to assert every removed znode separately.
 */
public class ZookeeperTestDataStorage extends SnapshotTestDataStorage implements KeyValueDataStorage {

    @Getter
    private final String name;
    private final ZookeeperSeeder seeder;
    private final ZookeeperConnectionProperties connection;
    private final ZookeeperStateCache snapshots;
    private final ZookeeperDiffCollapser diffCollapser = new ZookeeperDiffCollapser();

    @Setter(onMethod_ = {@Autowired, @Lazy})
    private InitializationService initializationService;

    /**
     * Creates a storage.
     *
     * @param name              storage name used in {@code <diff storage="...">}
     * @param seeder            declaration reconciler
     * @param reader            managed tree reader
     * @param codec             path-aware node serde
     * @param connection        connection settings
     * @param changeTracker     subtree change tracker
     * @param objectsDifference diff engine
     */
    public ZookeeperTestDataStorage(String name, ZookeeperSeeder seeder, ZookeeperTreeReader reader,
                                    ZookeeperNodeSerde codec,
                                    ZookeeperConnectionProperties connection,
                                    ZookeeperChangeTracker changeTracker,
                                    ObjectsDifference objectsDifference) {
        super(objectsDifference);
        this.name = name;
        this.seeder = seeder;
        this.connection = connection;
        this.snapshots = new ZookeeperStateCache(reader, codec, changeTracker);
    }

    /**
     * Reads the managed subtree as the current snapshot.
     * <p>
     * When the previous apply or clear already produced the complete snapshot, it is returned
     * without a network request. Otherwise, the change tracker decides whether the previous
     * snapshot is still current; a changed tree is refreshed from the changed paths without another
     * sync, because the tracker barrier has already synchronized the connected server.
     *
     * @return sorted snapshot of logical nodes
     * @throws Exception when ZooKeeper reports a failure
     */
    @Override
    protected Map<String, Object> doGetCurrentValue() throws Exception {
        return invalidating(snapshots::getCurrentSnapshot);
    }

    /**
     * Marks the beginning of a test. The baseline itself may come from the applied init state, but
     * this method always runs so the storage never skips the baseline decision. A write operation
     * that runs before the init read is included; an asynchronous reaction to the init is part of the test
     * and should be awaited explicitly when the test asserts it.
     */
    @Override
    protected void beforePrepareForTest() {
        snapshots.beginTest();
        markAffected();
    }

    /**
     * Applies a {@code KeyValueStorageInit} declaration.
     * <p>
     * The current tree is taken from the cache when the change tracker confirms that nothing
     * changed; otherwise it is refreshed from the paths reported by the watch or read fully when
     * the watch cannot be trusted. A successful apply returns the resulting snapshot, which
     * becomes the next baseline.
     *
     * @param declared         complete declared state
     * @param changed          entries new or changed since the previous declaration
     * @param removeUnexpected whether entries absent from the declaration are removed
     * @throws Exception when ZooKeeper reports a failure
     */
    @Override
    public void applyInit(Map<Object, Object> declared, Map<Object, Object> changed, boolean removeUnexpected)
            throws Exception {
        ZookeeperApplyMode mode = ZookeeperApplyMode.of(removeUnexpected);
        invalidating(() -> {
            ZookeeperSnapshot current = snapshots.getCurrentState();
            ZookeeperApplyResult result = seeder.apply(declared, changed, mode, current);
            snapshots.acceptSnapshot(result.snapshot());
            if (snapshots.isOutsideTest()) {
                creditOwnWrites(result.executed());
            }
            if (result.applied()) {
                markAffected();
            }
            return null;
        });
    }

    /**
     * Removes every managed node below the configured root.
     * <p>
     * The tree is taken from the cache when the change tracker confirms that nothing changed;
     * otherwise it is refreshed from the paths reported by the watch or read fully. The managed
     * tree is empty after a successful clear, so the next baseline is known without a read.
     *
     * @throws Exception when ZooKeeper reports a failure
     */
    @Override
    public void clearAll() throws Exception {
        invalidating(() -> {
            ZookeeperSnapshot current = snapshots.getCurrentState();
            ZookeeperApplyResult result = seeder.clearAll(current);
            snapshots.acceptSnapshot(result.snapshot());
            if (snapshots.isOutsideTest()) {
                creditOwnWrites(result.executed());
            }
            if (result.applied()) {
                markAffected();
            }
            return null;
        });
    }

    /**
     * Computes the difference and invalidates the applied init state when something changed, so
     * the declaration is restored before the next case. When the change tracker reports no
     * changes, the diff is empty and the tree is not read; a delete-only change is also applied
     * without reading the removed data.
     *
     * @return difference entries, empty when nothing changed
     * @throws Exception when ZooKeeper or the diff engine fails
     */
    @Override
    public List<DiffEntry> getDiff() throws Exception {
        snapshots.discardPrepared();
        try {
            return invalidating(() -> {
                ZookeeperChange change = snapshots.checkForChanges();
                if (change.isUnchanged()) {
                    return List.of();
                }
                snapshots.useChange(change);
                return computeDiff();
            });
        } finally {
            snapshots.endTest();
        }
    }

    /**
     * Runs a cache operation and invalidates the cached tree when it fails, so the next call reads
     * the server again instead of trusting a partially updated baseline.
     *
     * @param action operation to run
     * @param <T>    result type
     * @return operation result
     * @throws Exception when the operation fails
     */
    private <T> T invalidating(Callable<T> action) throws Exception {
        try {
            return action.call();
        } catch (Exception e) {
            snapshots.invalidate();
            throw e;
        }
    }

    private void creditOwnWrites(ZookeeperPlan plan) {
        if (plan.isEmpty() || !snapshots.isTrackingActive()) {
            return;
        }
        snapshots.creditOwnMutations(plan);
    }

    private List<DiffEntry> computeDiff() throws Exception {
        List<DiffEntry> diff = super.getDiff();
        if (connection.isCollapseDeletedSubtrees()) {
            diff = diffCollapser.collapseDeletedSubtrees(diff);
        }
        if (!diff.isEmpty()) {
            initializationService.changeCurrentStatus(KeyValueStorageInit.class);
        }
        return diff;
    }
}
