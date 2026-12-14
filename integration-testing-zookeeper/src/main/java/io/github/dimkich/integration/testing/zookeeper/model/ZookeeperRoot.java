package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Managed subtree boundary.
 * <p>
 * The root itself is not a managed node: a declaration and a snapshot entry are always a strict
 * descendant of it. The server root is a valid boundary and contains every non-root path.
 *
 * @param path normalized absolute root path
 */
public record ZookeeperRoot(ZookeeperPath path) {

    public ZookeeperRoot {
        if (path == null) {
            throw new IllegalStateException("ZooKeeper root path must not be null");
        }
    }

    /**
     * Returns whether the managed subtree is the server root.
     *
     * @return {@code true} for {@code /}
     */
    public boolean isServerRoot() {
        return path.isRoot();
    }

    /**
     * Returns whether the path is a strict descendant of the managed root.
     *
     * @param candidate absolute znode path
     * @return {@code true} when the path is managed
     */
    public boolean contains(ZookeeperPath candidate) {
        return candidate != null && candidate.isDescendantOf(path);
    }
}
