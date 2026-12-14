package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * How a tree read is synchronized with the connected server.
 * <p>
 * A synced read sends its own {@code sync} request. A drained read relies on the change tracker
 * barrier, whose write guarantees that the connected server has already applied every earlier
 * change. The mode belongs to the model refresh decision; the storage only executes the resulting
 * read.
 */
public enum ZookeeperReadMode {

    /**
     * The read sends a {@code sync} request first.
     */
    SYNCED,

    /**
     * The read relies on a completed change tracker barrier.
     */
    DRAINED
}
