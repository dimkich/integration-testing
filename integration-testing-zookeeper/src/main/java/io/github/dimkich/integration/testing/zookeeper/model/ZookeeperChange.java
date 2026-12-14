package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.List;

/**
 * Result of a change check of the managed subtree.
 * <p>
 * The value is the shared language of the watch ledger, the change tracker and the snapshot
 * refresh policy. A path is either unchanged, changed and requiring a read, or deleted and
 * requiring only a subtree removal. A lost watch or an unavailable tracker requires a full read.
 * <p>
 * The value also owns the decision what to do with the change: {@link #refresh()} returns the
 * complete refresh action with its coverage and synchronization mode. The storage only executes
 * the action, so the refresh policy is a model concern and does not depend on the network.
 */
public sealed interface ZookeeperChange {

    /**
     * Returns whether nothing changed since the previous check.
     *
     * @return {@code true} for {@link Unchanged}
     */
    default boolean isUnchanged() {
        return this instanceof Unchanged;
    }

    /**
     * Returns the managed paths of the change.
     *
     * @return changed or deleted paths; empty when the change carries no paths
     */
    default ZookeeperPathSet paths() {
        return new ZookeeperPathSet(List.of());
    }

    /**
     * Returns whether the whole managed subtree must be read.
     *
     * @return {@code true} for a lost watch or an unavailable tracker
     */
    default boolean isFullReadRequired() {
        ZookeeperRefresh refresh = refresh();
        return refresh instanceof ZookeeperRefresh.Read read && read.coverage().isComplete();
    }

    /**
     * Returns the refresh action that the snapshot must execute.
     *
     * @return refresh action of the change
     */
    ZookeeperRefresh refresh();

    /**
     * Nothing changed since the previous check.
     */
    record Unchanged() implements ZookeeperChange {

        @Override
        public ZookeeperRefresh refresh() {
            return new ZookeeperRefresh.None();
        }
    }

    /**
     * Managed paths changed and must be read.
     *
     * @param paths changed managed paths, not empty
     */
    record Changed(ZookeeperPathSet paths) implements ZookeeperChange {

        public Changed {
            if (paths == null || paths.isEmpty()) {
                throw new IllegalArgumentException("A changed result requires at least one path");
            }
        }

        @Override
        public ZookeeperRefresh refresh() {
            return new ZookeeperRefresh.Read(new ZookeeperCoverage.Partial(paths),
                    ZookeeperReadMode.DRAINED);
        }
    }

    /**
     * Managed paths were deleted; their subtrees can be removed without reading the data.
     *
     * @param paths deleted managed paths, not empty
     */
    record Deleted(ZookeeperPathSet paths) implements ZookeeperChange {

        public Deleted {
            if (paths == null || paths.isEmpty()) {
                throw new IllegalArgumentException("A deleted result requires at least one path");
            }
        }

        @Override
        public ZookeeperRefresh refresh() {
            return new ZookeeperRefresh.Remove(paths);
        }
    }

    /**
     * The session or the watch was replaced; the whole tree must be read after a drain.
     */
    record Lost() implements ZookeeperChange {

        @Override
        public ZookeeperRefresh refresh() {
            return new ZookeeperRefresh.Read(new ZookeeperCoverage.Complete(),
                    ZookeeperReadMode.DRAINED);
        }
    }

    /**
     * The watch or the barrier is not working; the whole tree must be read with a sync.
     */
    record Unavailable() implements ZookeeperChange {

        @Override
        public ZookeeperRefresh refresh() {
            return new ZookeeperRefresh.Read(new ZookeeperCoverage.Complete(),
                    ZookeeperReadMode.SYNCED);
        }
    }
}
