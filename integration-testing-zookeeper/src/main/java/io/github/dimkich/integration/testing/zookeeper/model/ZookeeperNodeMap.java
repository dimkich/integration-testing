package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.AbstractMap;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/**
 * Immutable sorted map of znode paths to values.
 * <p>
 * The map is the common collection of the model: a raw tree, a logical snapshot and a batched read
 * result all use it. It owns the path-based transformations, so subtree removal and merging are
 * implemented once instead of being repeated for every map type. The map implements the ordinary
 * {@link Map} contract, so callers keep using {@code get}, {@code containsKey} and {@code size}.
 *
 * @param <T> node value type
 */
public final class ZookeeperNodeMap<T> extends AbstractMap<ZookeeperPath, T> {

    private final NavigableMap<ZookeeperPath, T> nodes;

    /**
     * Creates an empty map.
     */
    public ZookeeperNodeMap() {
        this(Map.of());
    }

    /**
     * Creates a map from the given entries. The entries are copied and sorted, so a caller cannot
     * change the map afterward.
     *
     * @param nodes node values by path
     */
    public ZookeeperNodeMap(Map<? extends ZookeeperPath, ? extends T> nodes) {
        if (nodes == null) {
            throw new IllegalArgumentException("A node map requires node entries");
        }
        TreeMap<ZookeeperPath, T> sorted = new TreeMap<>();
        for (Map.Entry<? extends ZookeeperPath, ? extends T> entry : nodes.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException("A node map must not contain a null key or value");
            }
            sorted.put(entry.getKey(), entry.getValue());
        }
        this.nodes = Collections.unmodifiableNavigableMap(sorted);
    }

    /**
     * Adopts an already sorted and validated map. The caller must not mutate the map afterward.
     *
     * @param nodes sorted node values by path
     */
    ZookeeperNodeMap(NavigableMap<ZookeeperPath, T> nodes) {
        this.nodes = Collections.unmodifiableNavigableMap(nodes);
    }

    @Override
    @SuppressWarnings("NullableProblems")
    public Set<Entry<ZookeeperPath, T>> entrySet() {
        return nodes.entrySet();
    }

    @Override
    public int size() {
        return nodes.size();
    }

    @Override
    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    @Override
    public T get(Object key) {
        return key instanceof ZookeeperPath path ? nodes.get(path) : null;
    }

    @Override
    public boolean containsKey(Object key) {
        return key instanceof ZookeeperPath path && nodes.containsKey(path);
    }

    @Override
    @SuppressWarnings("NullableProblems")
    public Set<ZookeeperPath> keySet() {
        return nodes.keySet();
    }

    /**
     * Returns the managed paths.
     *
     * @return immutable sorted path set
     */
    public ZookeeperPathSet paths() {
        return new ZookeeperPathSet(nodes.navigableKeySet());
    }

    /**
     * Returns a map with the given node added or replaced.
     *
     * @param path absolute znode path
     * @param node node value
     * @return new map
     */
    public ZookeeperNodeMap<T> with(ZookeeperPath path, T node) {
        if (path == null || node == null) {
            throw new IllegalArgumentException("A node map update requires a path and a node");
        }
        TreeMap<ZookeeperPath, T> extended = new TreeMap<>(nodes);
        extended.put(path, node);
        return new ZookeeperNodeMap<>(extended);
    }

    /**
     * Returns a map with all given nodes added or replaced.
     *
     * @param more node values by path
     * @return this map when there is nothing to add, a new map otherwise
     */
    public ZookeeperNodeMap<T> withAll(Map<? extends ZookeeperPath, ? extends T> more) {
        if (more == null) {
            throw new IllegalArgumentException("A node map update requires node entries");
        }
        if (more.isEmpty()) {
            return this;
        }
        TreeMap<ZookeeperPath, T> extended = new TreeMap<>(nodes);
        for (Map.Entry<? extends ZookeeperPath, ? extends T> entry : more.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException("A node map must not contain a null key or value");
            }
            extended.put(entry.getKey(), entry.getValue());
        }
        return new ZookeeperNodeMap<>(extended);
    }

    /**
     * Returns a map without the given path.
     *
     * @param path absolute znode path
     * @return this map when the path is absent, a new map otherwise
     */
    public ZookeeperNodeMap<T> without(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A node map removal requires a path");
        }
        if (!nodes.containsKey(path)) {
            return this;
        }
        TreeMap<ZookeeperPath, T> reduced = new TreeMap<>(nodes);
        reduced.remove(path);
        return new ZookeeperNodeMap<>(reduced);
    }

    /**
     * Returns a map with the entries of another map added or replaced.
     *
     * @param other nodes to merge
     * @return new map
     */
    public ZookeeperNodeMap<T> merge(ZookeeperNodeMap<T> other) {
        if (other == null) {
            throw new IllegalArgumentException("A node map merge requires another map");
        }
        return withAll(other);
    }

    /**
     * Removes the given path and all its descendants.
     *
     * @param path absolute znode path
     * @return this map when the path and its descendants are absent, a new map otherwise
     */
    public ZookeeperNodeMap<T> removeSubtree(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A node map removal requires a path");
        }
        if (subtreeAbsent(path)) {
            return this;
        }
        TreeMap<ZookeeperPath, T> remaining = new TreeMap<>(nodes);
        removeSubtree(remaining, path);
        return new ZookeeperNodeMap<>(remaining);
    }

    private boolean subtreeAbsent(ZookeeperPath path) {
        ZookeeperPath first = nodes.ceilingKey(path);
        return first == null || (!first.equals(path) && !first.isDescendantOf(path));
    }

    /**
     * Removes the given paths and all their descendants.
     *
     * @param paths absolute znode paths
     * @return this map when there is nothing to remove, a new map otherwise
     */
    public ZookeeperNodeMap<T> removeSubtrees(Collection<ZookeeperPath> paths) {
        if (paths == null) {
            throw new IllegalArgumentException("A node map removal requires paths");
        }
        if (paths.isEmpty()) {
            return this;
        }
        TreeMap<ZookeeperPath, T> remaining = null;
        for (ZookeeperPath path : paths) {
            if (path == null) {
                throw new IllegalArgumentException("A node map removal requires non-null paths");
            }
            if (remaining == null) {
                if (subtreeAbsent(path)) {
                    continue;
                }
                remaining = new TreeMap<>(nodes);
            }
            removeSubtree(remaining, path);
        }
        return remaining == null ? this : new ZookeeperNodeMap<>(remaining);
    }

    /**
     * Removes the path and its descendants from a mutable copy of this map.
     *
     * @param values mutable copy of the node entries
     * @param path   absolute znode path
     */
    void removeSubtree(TreeMap<ZookeeperPath, T> values, ZookeeperPath path) {
        Iterator<ZookeeperPath> iterator = values.tailMap(path, true).keySet().iterator();
        while (iterator.hasNext()) {
            ZookeeperPath key = iterator.next();
            if (!key.equals(path) && !key.isDescendantOf(path)) {
                break;
            }
            iterator.remove();
        }
    }
}
