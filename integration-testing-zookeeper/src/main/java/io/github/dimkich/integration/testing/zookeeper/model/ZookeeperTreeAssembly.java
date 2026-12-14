package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Builds a managed tree breadth-first from batched level reads.
 * <p>
 * The assembly owns the traversal state of a complete read: the current level, the root data and
 * the collected descendants. Storage only fetches the level from the server and passes it to
 * {@link #accept(ZookeeperTreeLevel)}. A node that disappears between two levels throws
 * {@link ZookeeperNodeVanishedException}, so the caller can retry the whole read.
 * <p>
 * Children hidden by the {@link ZookeeperScope} are not added to the next level, so an ignored or
 * reserved subtree is not read at all.
 */
public final class ZookeeperTreeAssembly {

    private final ZookeeperScope scope;
    private final TreeMap<ZookeeperPath, ZookeeperRawNode> nodes = new TreeMap<>();

    private List<ZookeeperPath> currentLevel;
    private ZookeeperRawNode rootNode;
    private boolean rootLevel = true;

    /**
     * Creates an assembly of a complete read.
     *
     * @param scope managed area of the connection
     */
    public ZookeeperTreeAssembly(ZookeeperScope scope) {
        if (scope == null) {
            throw new IllegalArgumentException("A tree assembly requires a managed scope");
        }
        this.scope = scope;
        this.currentLevel = List.of(scope.rootPath());
    }

    /**
     * Returns the paths of the level that must be read next.
     *
     * @return immutable sorted path level; empty when the assembly is complete
     */
    public List<ZookeeperPath> currentLevel() {
        return currentLevel;
    }

    /**
     * Returns whether the whole managed subtree has been assembled.
     *
     * @return {@code true} when there is no level left to read
     */
    public boolean isComplete() {
        return currentLevel.isEmpty();
    }

    /**
     * Applies a batched read result of the current level.
     *
     * @param level batched data and children of the current level
     * @throws ZookeeperNodeVanishedException when a managed node of the level does not exist
     */
    public void accept(ZookeeperTreeLevel level) {
        if (level == null) {
            throw new IllegalArgumentException("A tree level is required");
        }
        if (isComplete()) {
            throw new IllegalStateException("The tree assembly has no level to accept");
        }
        List<ZookeeperPath> next = new ArrayList<>();
        for (ZookeeperPath path : currentLevel) {
            ZookeeperTreeLevel.Entry entry = level.get(path);
            if (entry == null) {
                if (rootLevel) {
                    rootNode = null;
                    currentLevel = List.of();
                    rootLevel = false;
                    return;
                }
                throw new ZookeeperNodeVanishedException(path);
            }
            if (rootLevel) {
                rootNode = entry.node();
            } else {
                nodes.put(path, entry.node());
            }
            // Children of distinct same-depth parents are disjoint sorted blocks, so appending
            // them in parent order keeps the next level sorted without a tree set.
            for (ZookeeperPath childPath : entry.children()) {
                if (scope.isManaged(childPath)) {
                    next.add(childPath);
                }
            }
        }
        rootLevel = false;
        currentLevel = List.copyOf(next);
    }

    /**
     * Returns the assembled tree.
     *
     * @return complete managed tree
     * @throws IllegalStateException when the assembly is not complete yet
     */
    public ZookeeperTree tree() {
        if (!isComplete()) {
            throw new IllegalStateException("The tree assembly is not complete");
        }
        // The assembly is complete: the tree may adopt the assembled map without another copy.
        return new ZookeeperTree(scope.root(), rootNode, new ZookeeperNodeMap<>(nodes),
                new ZookeeperCoverage.Complete());
    }

    /**
     * Returns the number of assembled descendants. Intended for diagnostics.
     *
     * @return descendant count
     */
    public int size() {
        return nodes.size();
    }

    /**
     * Returns the assembled descendants. Intended for diagnostics.
     *
     * @return immutable descendant map
     */
    public ZookeeperNodeMap<ZookeeperRawNode> nodes() {
        return new ZookeeperNodeMap<>(new TreeMap<>(nodes));
    }
}
