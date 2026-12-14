package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Managed area of one connection: the subtree boundary and the membership policy.
 * <p>
 * The scope is the single value that answers whether a path belongs to the framework management.
 * A path is managed when it is a strict descendant of the root and the policy does not hide it as
 * an ignored or reserved subtree. The declaration, the tree assembly, the reader, the seeder and
 * the change tracker all use the same value instead of threading the root and the policy
 * separately.
 * <p>
 * The scope is a pure model value: the policy is the only dependency, and it is a narrow port, so
 * the scope does not depend on the schema registry or on the ZooKeeper client.
 *
 * @param root   managed subtree boundary
 * @param policy managed path policy
 */
public record ZookeeperScope(ZookeeperRoot root, ZookeeperPathPolicy policy) {

    public ZookeeperScope {
        if (root == null || policy == null) {
            throw new IllegalArgumentException("A ZooKeeper scope requires a root and a policy");
        }
    }

    /**
     * Returns the path of the managed subtree boundary.
     *
     * @return normalized root path
     */
    public ZookeeperPath rootPath() {
        return root.path();
    }

    /**
     * Returns whether the managed subtree is the server root.
     *
     * @return {@code true} for {@code /}
     */
    public boolean isServerRoot() {
        return root.isServerRoot();
    }

    /**
     * Returns whether the path is a strict descendant of the managed root.
     *
     * @param path absolute znode path
     * @return {@code true} when the path is inside the managed subtree
     */
    public boolean contains(ZookeeperPath path) {
        return root.contains(path);
    }

    /**
     * Returns whether the path belongs to the framework management.
     *
     * @param path absolute znode path
     * @return {@code true} when the path is inside the managed subtree and the policy manages it
     */
    public boolean isManaged(ZookeeperPath path) {
        return root.contains(path) && policy.isManaged(path);
    }

    /**
     * Requires the path to be declarable.
     * <p>
     * The two checks are reported separately: a path outside the managed root and a path inside an
     * ignored or reserved subtree are different configuration mistakes.
     *
     * @param path absolute znode path
     * @throws IllegalStateException when the path is outside the managed root or not managed
     */
    public void requireManaged(ZookeeperPath path) {
        if (!root.contains(path)) {
            throw new IllegalStateException("ZooKeeper node path '" + path
                    + "' must be a descendant of the managed root '" + root.path() + "'");
        }
        if (!policy.isManaged(path)) {
            throw new IllegalStateException("ZooKeeper path '" + path
                    + "' is inside an ignored or reserved subtree and cannot be declared");
        }
    }
}
