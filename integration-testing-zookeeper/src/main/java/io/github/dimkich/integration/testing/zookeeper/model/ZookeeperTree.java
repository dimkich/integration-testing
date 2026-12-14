package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.Map;

/**
 * Raw snapshot of one managed subtree.
 * <p>
 * The tree is the transport value of a read: it carries the raw data of the managed root and its
 * managed descendants exactly as the server returned them. {@link ZookeeperSnapshot} converts it
 * once into the managed state, so the tree itself has no serde dependency and no transitions
 * beyond the read.
 * <p>
 * The {@link ZookeeperCoverage} tells whether the read observed the whole managed subtree or only
 * the requested paths. A complete tree can be used to find unexpected nodes; a partial tree carries
 * the requested paths itself, so a merge cannot combine a tree with a different path set.
 *
 * @param root     managed subtree boundary
 * @param rootNode raw data of the root, {@code null} when the root does not exist
 * @param nodes    managed descendants by path, sorted
 * @param coverage how much of the managed subtree the read covers
 */
public record ZookeeperTree(
        ZookeeperRoot root,
        ZookeeperRawNode rootNode,
        ZookeeperNodeMap<ZookeeperRawNode> nodes,
        ZookeeperCoverage coverage) {

    public ZookeeperTree {
        if (root == null || nodes == null || coverage == null) {
            throw new IllegalArgumentException(
                    "A tree requires a root, node entries and a coverage");
        }
    }

    /**
     * Creates an empty complete tree of a managed subtree whose root does not exist.
     *
     * @param root managed subtree boundary
     */
    public ZookeeperTree(ZookeeperRoot root) {
        this(root, null, new ZookeeperNodeMap<>(), new ZookeeperCoverage.Complete());
    }

    /**
     * Creates a tree from a map of descendants.
     *
     * @param root     managed subtree boundary
     * @param rootNode raw data of the root, may be {@code null}
     * @param nodes    managed descendants
     * @param coverage how much of the managed subtree the read covers
     */
    public ZookeeperTree(ZookeeperRoot root, ZookeeperRawNode rootNode,
                         Map<ZookeeperPath, ZookeeperRawNode> nodes,
                         ZookeeperCoverage coverage) {
        this(root, rootNode, new ZookeeperNodeMap<>(nodes), coverage);
    }

    /**
     * Creates a complete tree from a map of descendants.
     *
     * @param root     managed subtree boundary
     * @param rootNode raw data of the root, may be {@code null}
     * @param nodes    managed descendants
     */
    public ZookeeperTree(ZookeeperRoot root, ZookeeperRawNode rootNode,
                         Map<ZookeeperPath, ZookeeperRawNode> nodes) {
        this(root, rootNode, nodes, new ZookeeperCoverage.Complete());
    }

    /**
     * Returns whether the managed root exists.
     *
     * @return {@code true} when the root exists
     */
    public boolean hasRoot() {
        return rootNode != null;
    }

    /**
     * Returns whether the managed root does not exist.
     *
     * @return {@code true} when the root is absent
     */
    public boolean isAbsent() {
        return rootNode == null;
    }

    /**
     * Returns whether the tree covers the whole managed subtree.
     *
     * @return {@code true} for a complete coverage
     */
    public boolean isComplete() {
        return coverage.isComplete();
    }

    /**
     * Returns the paths that the read requested.
     *
     * @return requested paths of a partial read; empty for a complete one
     */
    public ZookeeperPathSet requestedPaths() {
        return coverage.paths();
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
     * Returns the number of managed descendants.
     *
     * @return descendant count
     */
    public int size() {
        return nodes.size();
    }

    /**
     * Returns the raw data of a managed descendant.
     *
     * @param path absolute znode path
     * @return raw node, or {@code null} when the path is not in the tree
     */
    public ZookeeperRawNode getNode(ZookeeperPath path) {
        return nodes.get(path);
    }
}
