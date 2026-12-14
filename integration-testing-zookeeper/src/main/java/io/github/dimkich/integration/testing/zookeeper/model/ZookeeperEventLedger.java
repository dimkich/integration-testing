package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Accounts for the watch events of a managed subtree and for the framework's own writes.
 * <p>
 * The ledger is fed from the ZooKeeper event thread and consumed from the test thread, so every
 * operation is synchronized. A path is considered unchanged only when the number of its events
 * matches the number of credited writes exactly; an extra event (an external write) or a missing
 * event makes the path readable. The ledger never guesses: any mismatch makes the path readable
 * again.
 * <p>
 * The result is the model change vocabulary: an empty result is {@link ZookeeperChange.Unchanged},
 * a changed path is {@link ZookeeperChange.Changed}, and a set of paths whose last event was a
 * deletion is {@link ZookeeperChange.Deleted}.
 */
public final class ZookeeperEventLedger {

    private final Map<ZookeeperPath, ZookeeperPathEvents> pathEvents = new LinkedHashMap<>();

    private long events;
    private long ownWrites;
    private long checkedEvents;
    private long checkedOwnWrites;
    private long activityEvents;

    /**
     * Records one watch event of a managed path.
     *
     * @param path managed path
     * @param kind event kind
     */
    public synchronized void record(ZookeeperPath path, ZookeeperEventKind kind) {
        if (path == null || kind == null || kind == ZookeeperEventKind.NONE) {
            throw new IllegalArgumentException("A recorded event requires a path and a real kind");
        }
        events++;
        pathEvents.compute(path, (key, current) -> current == null
                ? new ZookeeperPathEvents(1, kind, 0)
                : current.withEvent(kind));
    }

    /**
     * Credits writes that the storage performed while establishing its baseline.
     *
     * @param paths paths written by the storage; duplicates mean repeated writes of one path
     */
    public synchronized void credit(Collection<ZookeeperPath> paths) {
        if (paths == null) {
            throw new IllegalArgumentException("A write credit requires paths");
        }
        for (ZookeeperPath path : paths) {
            if (path == null) {
                throw new IllegalArgumentException("A write credit requires non-null paths");
            }
            ownWrites++;
            pathEvents.compute(path, (key, current) -> current == null
                    ? new ZookeeperPathEvents(0, ZookeeperEventKind.NONE, 1)
                    : current.withOwnWrite());
        }
    }

    /**
     * Credits the paths of writes that the storage performed.
     *
     * @param mutations executed mutations
     */
    public synchronized void creditMutations(Collection<ZookeeperMutation> mutations) {
        if (mutations == null) {
            throw new IllegalArgumentException("A write credit requires mutations");
        }
        for (ZookeeperMutation mutation : mutations) {
            if (mutation == null) {
                throw new IllegalArgumentException("A write credit requires non-null mutations");
            }
            ZookeeperPath path = mutation.path();
            ownWrites++;
            pathEvents.compute(path, (key, current) -> current == null
                    ? new ZookeeperPathEvents(0, ZookeeperEventKind.NONE, 1)
                    : current.withOwnWrite());
        }
    }

    /**
     * Consumes the events accumulated since the previous check.
     *
     * @return change result; {@link ZookeeperChange.Unchanged} when nothing happened
     */
    public synchronized ZookeeperChange take() {
        boolean eventChanged = events != checkedEvents;
        boolean writeChanged = ownWrites != checkedOwnWrites;
        boolean changed = eventChanged || writeChanged;
        checkedEvents = events;
        checkedOwnWrites = ownWrites;
        activityEvents = events;
        if (!changed) {
            pathEvents.clear();
            return new ZookeeperChange.Unchanged();
        }
        TreeSet<ZookeeperPath> paths = new TreeSet<>();
        boolean deleteOnly = true;
        for (Map.Entry<ZookeeperPath, ZookeeperPathEvents> entry : pathEvents.entrySet()) {
            ZookeeperPathEvents value = entry.getValue();
            if (value.events() > value.ownWrites()) {
                paths.add(entry.getKey());
                if (value.kind() != ZookeeperEventKind.DELETED) {
                    deleteOnly = false;
                }
            } else if (value.events() < value.ownWrites()) {
                paths.add(entry.getKey());
                deleteOnly = false;
            }
        }
        pathEvents.clear();
        if (paths.isEmpty()) {
            return new ZookeeperChange.Unchanged();
        }
        ZookeeperPathSet changedPaths = new ZookeeperPathSet(paths);
        return deleteOnly
                ? new ZookeeperChange.Deleted(changedPaths)
                : new ZookeeperChange.Changed(changedPaths);
    }

    /**
     * Takes the activity accumulated since the previous call without consuming the changed paths.
     * <p>
     * The wait-completion phase only needs to know whether new events arrived; the paths are still
     * consumed later by {@link #take()} when the storage reads the tree.
     *
     * @return {@code true} when at least one event was recorded since the previous call
     */
    public synchronized boolean takeActivity() {
        boolean active = events != activityEvents;
        activityEvents = events;
        return active;
    }

    /**
     * Drops all accumulated events without reporting them.
     */
    public synchronized void reset() {
        checkedEvents = events;
        checkedOwnWrites = ownWrites;
        activityEvents = events;
        pathEvents.clear();
    }
}
