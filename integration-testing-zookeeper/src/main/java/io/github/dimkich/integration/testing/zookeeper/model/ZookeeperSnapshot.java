package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Point-in-time state of a managed subtree.
 * <p>
 * The snapshot is the single state value of the model. Every managed node is kept as one
 * {@link Entry} that carries the raw data read from the server together with its logical value,
 * so the planner and the diff cannot observe two different versions of the same znode. The raw
 * tree of a read is only a transport value: the snapshot converts it once and owns every later
 * transition.
 * <p>
 * The {@link ZookeeperCoverage} says whether the snapshot knows the whole managed subtree or only
 * a set of paths. A partial refresh reads the changed paths only and deserializes only those
 * paths; unchanged entries are kept. A path absent from the partial result was deleted, so its
 * whole subtree is removed. When a partial result cannot be merged because a parent is missing,
 * {@link #updatedBy(ZookeeperTree, ZookeeperNodeSerde)} returns {@code null} and the caller must
 * read the whole tree. A delete-only change is applied by {@link #removeSubtrees(ZookeeperPathSet)}
 * without reading the server.
 * <p>
 * A successful apply derives the next snapshot from the executed plan without a server read:
 * {@link #applied(ZookeeperPlan, ZookeeperNodeSerde)} folds the creation, update and deletion
 * mutations into the current state, so the plan is the single source of truth for both the
 * requests sent to the server and the resulting snapshot.
 */
@Getter
public final class ZookeeperSnapshot {

    /**
     * Managed subtree boundary.
     */
    private final ZookeeperRoot root;

    /**
     * Raw data of the managed root, {@code null} when the root does not exist.
     */
    private final ZookeeperRawNode rootRaw;

    /**
     * Logical value of the managed root, {@code null} when the root does not exist.
     */
    private final ZookeeperNode rootNode;

    /**
     * Managed descendants with their raw and logical values, sorted by path.
     */
    private final ZookeeperNodeMap<Entry> nodes;

    /**
     * How much of the managed subtree the snapshot covers.
     */
    private final ZookeeperCoverage coverage;

    /**
     * Creates a snapshot from a raw tree.
     * <p>
     * An absent root means that the whole managed subtree is empty, so such a snapshot always
     * covers the whole subtree even when the read itself was partial.
     *
     * @param tree  raw tree
     * @param serde path-aware node serde
     */
    public ZookeeperSnapshot(ZookeeperTree tree, ZookeeperNodeSerde serde) {
        if (tree == null || serde == null) {
            throw new IllegalArgumentException("A snapshot requires a tree and a serde");
        }
        this.root = tree.root();
        this.rootRaw = tree.rootNode();
        this.rootNode = rootRaw == null ? null : serde.read(tree.rootPath(), rootRaw);
        this.nodes = entries(tree, serde);
        this.coverage = tree.isAbsent() ? new ZookeeperCoverage.Complete() : tree.coverage();
    }

    private ZookeeperSnapshot(ZookeeperRoot root, ZookeeperRawNode rootRaw, ZookeeperNode rootNode,
                              ZookeeperNodeMap<Entry> nodes, ZookeeperCoverage coverage) {
        this.root = root;
        this.rootRaw = rootRaw;
        this.rootNode = rootNode;
        this.nodes = nodes;
        this.coverage = coverage;
    }

    /**
     * Returns whether the snapshot covers the whole managed subtree.
     *
     * @return {@code true} for a complete coverage
     */
    public boolean isComplete() {
        return coverage.isComplete();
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
     * Returns whether the managed root exists and is ephemeral.
     *
     * @return {@code true} for an existing ephemeral root
     */
    public boolean isRootEphemeral() {
        return rootNode != null && rootNode.isEphemeral();
    }

    /**
     * Returns the managed descendant paths.
     *
     * @return immutable sorted path set
     */
    public ZookeeperPathSet managedPaths() {
        return nodes.paths();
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
     * Returns the logical value of a managed descendant.
     *
     * @param path absolute znode path
     * @return logical node, or {@code null} when the path is not in the snapshot
     */
    public ZookeeperNode getNode(ZookeeperPath path) {
        Entry entry = nodes.get(path);
        return entry == null ? null : entry.logical();
    }

    /**
     * Returns the raw data of a managed descendant.
     *
     * @param path absolute znode path
     * @return raw node, or {@code null} when the path is not in the snapshot
     */
    public ZookeeperRawNode getRawNode(ZookeeperPath path) {
        Entry entry = nodes.get(path);
        return entry == null ? null : entry.raw();
    }

    /**
     * Converts the logical nodes into the textual snapshot of the core storage contract.
     *
     * @return sorted snapshot, empty when the managed root does not exist
     */
    public Map<String, Object> asMap() {
        // The node map already iterates in path order, so insertion order is the sorted order.
        int capacity = Math.max(1, (int) (nodes.size() / 0.75f) + 1);
        Map<String, Object> snapshot = new LinkedHashMap<>(capacity);
        for (Map.Entry<ZookeeperPath, Entry> entry : nodes.entrySet()) {
            snapshot.put(entry.getKey().value(), entry.getValue().logical());
        }
        return snapshot;
    }

    /**
     * Removes deleted subtrees from the snapshot.
     *
     * @param paths deleted managed paths
     * @return snapshot without the deleted subtrees
     */
    public ZookeeperSnapshot removeSubtrees(ZookeeperPathSet paths) {
        if (paths == null) {
            throw new IllegalArgumentException("A snapshot removal requires paths");
        }
        if (paths.contains(root.path())) {
            return new ZookeeperSnapshot(root, null, null, new ZookeeperNodeMap<>(),
                    new ZookeeperCoverage.Complete());
        }
        return new ZookeeperSnapshot(root, rootRaw, rootNode, nodes.removeSubtrees(paths),
                coverage);
    }

    /**
     * Merges a read into this snapshot.
     * <p>
     * A complete read replaces the state and its coverage. A partial read deserializes only the
     * covered paths; an absent path is deleted with its descendants. The resulting coverage is
     * the union of both sides, so merging two partial snapshots never claims to know the whole
     * subtree. An absent root means that the whole subtree is empty and is always complete.
     *
     * @param read  read result carrying its coverage
     * @param serde path-aware node serde
     * @return merged snapshot, or {@code null} when a full read is required
     */
    public ZookeeperSnapshot updatedBy(ZookeeperTree read, ZookeeperNodeSerde serde) {
        if (read == null || serde == null) {
            throw new IllegalArgumentException("A snapshot update requires a read and a serde");
        }
        if (read.isAbsent()) {
            if (rootRaw == null && nodes.isEmpty() && coverage.isComplete()) {
                return this;
            }
            return new ZookeeperSnapshot(root, null, null, new ZookeeperNodeMap<>(),
                    new ZookeeperCoverage.Complete());
        }
        if (read.isComplete()) {
            return updatedByComplete(read, serde);
        }
        ZookeeperRawNode mergedRootRaw = read.rootNode();
        ZookeeperNode mergedRootNode = mergedRootNode(mergedRootRaw, serde);
        TreeMap<ZookeeperPath, Entry> merged = null;
        // Textual order is parent-first, so a requested parent is merged before its children.
        for (ZookeeperPath path : read.requestedPaths()) {
            if (path.equals(root.path())) {
                continue;
            }
            ZookeeperRawNode raw = read.getNode(path);
            if (raw == null) {
                if (merged == null) {
                    merged = new TreeMap<>(nodes);
                }
                nodes.removeSubtree(merged, path);
                continue;
            }
            Entry existing = merged == null ? nodes.get(path) : merged.get(path);
            if (existing != null) {
                if (sameRaw(existing.raw(), raw)) {
                    continue;
                }
                if (merged == null) {
                    merged = new TreeMap<>(nodes);
                }
                merged.put(path, new Entry(raw, serde.read(path, raw)));
                continue;
            }
            ZookeeperPath parent = path.parent();
            if (!parent.equals(root.path())) {
                boolean parentKnown = merged == null
                        ? nodes.containsKey(parent) : merged.containsKey(parent);
                if (!parentKnown) {
                    return null;
                }
            }
            if (merged == null) {
                merged = new TreeMap<>(nodes);
            }
            merged.put(path, new Entry(raw, serde.read(path, raw)));
        }
        ZookeeperNodeMap<Entry> resultNodes = merged == null
                ? nodes : new ZookeeperNodeMap<>(merged);
        ZookeeperCoverage mergedCoverage = coverage.mergedWith(read.coverage());
        if (merged == null && mergedRootNode == rootNode && mergedCoverage == coverage) {
            return this;
        }
        return new ZookeeperSnapshot(root, mergedRootRaw, mergedRootNode, resultNodes,
                mergedCoverage);
    }

    /**
     * Replaces the state with a complete read, reusing the entries whose raw data did not change.
     * <p>
     * The serde is called only for new or changed paths, and an identical read returns this
     * snapshot without a copy. A read of another managed root cannot reuse the entries and is
     * converted from scratch.
     *
     * @param read  complete read result
     * @param serde path-aware node serde
     * @return snapshot after the read
     */
    private ZookeeperSnapshot updatedByComplete(ZookeeperTree read, ZookeeperNodeSerde serde) {
        if (!root.equals(read.root())) {
            return new ZookeeperSnapshot(read, serde);
        }
        ZookeeperRawNode readRootRaw = read.rootNode();
        boolean rootUnchanged = sameRaw(rootRaw, readRootRaw);
        boolean sameNodes = read.nodes().size() == nodes.size() && sameEntries(read);
        if (sameNodes) {
            ZookeeperNode resultRootNode = rootUnchanged
                    ? rootNode : serde.read(root.path(), readRootRaw);
            if (rootUnchanged && coverage.isComplete()) {
                return this;
            }
            return new ZookeeperSnapshot(root, readRootRaw, resultRootNode, nodes,
                    read.coverage());
        }
        TreeMap<ZookeeperPath, Entry> merged = new TreeMap<>();
        for (Map.Entry<ZookeeperPath, ZookeeperRawNode> entry : read.nodes().entrySet()) {
            ZookeeperPath path = entry.getKey();
            ZookeeperRawNode raw = entry.getValue();
            Entry existing = nodes.get(path);
            if (existing != null && sameRaw(existing.raw(), raw)) {
                merged.put(path, existing);
            } else {
                merged.put(path, new Entry(raw, serde.read(path, raw)));
            }
        }
        ZookeeperNode resultRootNode = rootUnchanged
                ? rootNode : serde.read(root.path(), readRootRaw);
        return new ZookeeperSnapshot(root, readRootRaw, resultRootNode,
                new ZookeeperNodeMap<>(merged), read.coverage());
    }

    private boolean sameEntries(ZookeeperTree read) {
        for (Map.Entry<ZookeeperPath, ZookeeperRawNode> entry : read.nodes().entrySet()) {
            Entry existing = nodes.get(entry.getKey());
            if (existing == null || !sameRaw(existing.raw(), entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns the snapshot that the server has after the plan was executed successfully.
     * <p>
     * The mutations are folded into the current state in plan order: a deletion removes the exact
     * node, while a creation or an update replaces its raw data and mode and deserializes the
     * logical value from the bytes that were actually sent. A deletion of the managed root makes
     * the whole subtree absent and complete, because no managed node can exist below an absent
     * root. Every other mutation preserves the current coverage: an additive apply over a partial
     * snapshot cannot become a complete baseline.
     * <p>
     * An empty plan changes nothing and returns this snapshot without a copy.
     *
     * @param plan  executed plan
     * @param serde path-aware node serde
     * @return snapshot after the application
     */
    public ZookeeperSnapshot applied(ZookeeperPlan plan, ZookeeperNodeSerde serde) {
        if (plan == null || serde == null) {
            throw new IllegalArgumentException("A snapshot application requires a plan and a serde");
        }
        if (plan.isEmpty()) {
            return this;
        }
        TreeMap<ZookeeperPath, Entry> resulting = new TreeMap<>(nodes);
        ZookeeperRawNode resultingRootRaw = rootRaw;
        ZookeeperNode resultingRootNode = rootNode;
        ZookeeperCoverage resultingCoverage = coverage;
        for (ZookeeperMutation mutation : plan.mutations()) {
            switch (mutation.kind()) {
                case DELETE -> {
                    if (mutation.path().equals(root.path())) {
                        resulting.clear();
                        resultingRootRaw = null;
                        resultingRootNode = null;
                        resultingCoverage = new ZookeeperCoverage.Complete();
                    } else {
                        resulting.remove(mutation.path());
                    }
                }
                case CREATE, UPDATE -> {
                    ZookeeperRawNode raw = writtenNode(mutation);
                    if (mutation.path().equals(root.path())) {
                        resultingRootRaw = raw;
                        resultingRootNode = serde.read(root.path(), raw);
                    } else {
                        resulting.put(mutation.path(),
                                new Entry(raw, serde.read(mutation.path(), raw)));
                    }
                }
            }
        }
        return new ZookeeperSnapshot(root, resultingRootRaw, resultingRootNode,
                new ZookeeperNodeMap<>(resulting), resultingCoverage);
    }

    private ZookeeperRawNode writtenNode(ZookeeperMutation mutation) {
        if (mutation instanceof ZookeeperMutation.Create create) {
            return new ZookeeperRawNode(create.data(), create.ephemeral());
        }
        ZookeeperMutation.Update update = (ZookeeperMutation.Update) mutation;
        return new ZookeeperRawNode(update.data(), update.ephemeral());
    }

    private ZookeeperNode mergedRootNode(ZookeeperRawNode mergedRootRaw, ZookeeperNodeSerde serde) {
        boolean unchanged = rootRaw != null && sameRaw(rootRaw, mergedRootRaw);
        return unchanged ? rootNode : serde.read(root.path(), mergedRootRaw);
    }

    private boolean sameRaw(ZookeeperRawNode first, ZookeeperRawNode second) {
        if (first == null || second == null) {
            return first == second;
        }
        return first.ephemeral() == second.ephemeral() && Arrays.equals(first.data(), second.data());
    }

    private static ZookeeperNodeMap<Entry> entries(ZookeeperTree tree, ZookeeperNodeSerde serde) {
        TreeMap<ZookeeperPath, Entry> entries = new TreeMap<>();
        for (Map.Entry<ZookeeperPath, ZookeeperRawNode> entry : tree.nodes().entrySet()) {
            ZookeeperPath path = entry.getKey();
            ZookeeperRawNode raw = entry.getValue();
            entries.put(path, new Entry(raw, serde.read(path, raw)));
        }
        return new ZookeeperNodeMap<>(entries);
    }

    /**
     * Raw and logical values of one managed node.
     *
     * @param raw     raw data read from the server
     * @param logical logical value after serde
     */
    public record Entry(ZookeeperRawNode raw, ZookeeperNode logical) {

        public Entry {
            if (raw == null || logical == null) {
                throw new IllegalArgumentException("A snapshot entry requires raw and logical nodes");
            }
        }
    }
}
