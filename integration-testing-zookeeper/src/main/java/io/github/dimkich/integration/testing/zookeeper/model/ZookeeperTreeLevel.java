package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.Map;

/**
 * Result of one batched read request.
 * <p>
 * A single {@code multiRead} returns the data and the children of several nodes at once. The
 * level stores both in one entry per path, so a node cannot be present in one half of the result
 * and absent from another. A missing node is reported per operation and does not fail the whole
 * batch, so an absent path is absent from the level entirely.
 * <p>
 * Child names are converted to absolute paths by the client boundary. The assembly can filter
 * the paths by the managed path policy directly, without reconstructing them.
 * <p>
 * The value is immutable: the entry map and the child path sets are copied on construction, so a
 * caller cannot change a level after it was returned by the client.
 *
 * @param entries node data and children by path
 */
public record ZookeeperTreeLevel(ZookeeperNodeMap<Entry> entries) {

    public ZookeeperTreeLevel {
        if (entries == null) {
            throw new IllegalArgumentException("A tree level requires entries");
        }
    }

    /**
     * Creates a level from a plain entry map.
     *
     * @param entries node data and children by path
     */
    public ZookeeperTreeLevel(Map<ZookeeperPath, Entry> entries) {
        this(new ZookeeperNodeMap<>(entries));
    }

    /**
     * Returns the entry of a path.
     *
     * @param path absolute znode path
     * @return entry, or {@code null} when the node does not exist
     */
    public Entry get(ZookeeperPath path) {
        return entries.get(path);
    }

    /**
     * Merges two chunk results that belong to the same traversal level.
     *
     * @param other chunk to merge into this result
     * @return merged result
     */
    public ZookeeperTreeLevel merge(ZookeeperTreeLevel other) {
        return new ZookeeperTreeLevel(entries.merge(other.entries));
    }

    /**
     * Data and children of one node of a read level.
     *
     * @param node     raw node data
     * @param children absolute child paths
     */
    public record Entry(ZookeeperRawNode node, ZookeeperPathSet children) {

        public Entry {
            if (node == null || children == null) {
                throw new IllegalArgumentException("A tree level entry requires a node and children");
            }
        }
    }
}
