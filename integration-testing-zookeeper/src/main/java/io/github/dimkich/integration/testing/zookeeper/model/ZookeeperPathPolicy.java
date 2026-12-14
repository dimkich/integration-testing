package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Policy that decides whether a path belongs to the managed subtree.
 * <p>
 * The policy is separate from {@link ZookeeperNodeSerde}: the declaration, the tree assembly and
 * the event tracker only need the managed flag, while the snapshot projection only needs the
 * serde. The schema registry implements both interfaces.
 */
public interface ZookeeperPathPolicy {

    /**
     * Returns whether the path is inside the framework management.
     *
     * @param path absolute znode path
     * @return {@code false} for a reserved or ignored subtree
     */
    boolean isManaged(ZookeeperPath path);
}
