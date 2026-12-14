package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Reserved subtrees that the framework never manages.
 * <p>
 * The system subtree belongs to the ZooKeeper server, and the framework subtree holds the
 * technical barrier of the change tracker. The framework never declares, reads or clears either
 * subtree. The policy
 * is an ordinary value object: the reserved paths are supplied by the configuration, so the model
 * does not depend on a static global constant.
 */
@Getter
@RequiredArgsConstructor
public final class ZookeeperReservedPaths {

    private final ZookeeperPath system;
    private final ZookeeperPath framework;

    /**
     * Checks whether the path belongs to a reserved subtree.
     *
     * @param path path to check
     * @return {@code true} for the system or the framework subtree
     */
    public boolean contains(ZookeeperPath path) {
        return path != null
                && (path.equals(system) || path.isDescendantOf(system)
                || path.equals(framework) || path.isDescendantOf(framework));
    }
}
