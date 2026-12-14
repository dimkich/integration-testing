package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Kind of a watch event of a managed znode.
 * <p>
 * The model owns the event vocabulary, so the ledger does not depend on the ZooKeeper client API.
 * The tracker maps the ZooKeeper event type to this enum at the infrastructure boundary.
 */
public enum ZookeeperEventKind {
    /** No event was observed; used for a path that has only credited writes. */
    NONE,
    /** The znode was created. */
    CREATED,
    /** The znode was deleted. */
    DELETED,
    /** The data of the znode changed. */
    DATA_CHANGED,
    /** The children of the znode changed. */
    CHILDREN_CHANGED
}
