package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NavigableSet;
import java.util.TreeSet;

/**
 * Immutable sorted set of absolute znode paths.
 * <p>
 * The set owns the path collection operations of the model: deduplication, ordering and the
 * different traversal orders. Paths are always compared by their textual value, so an iteration
 * over the set is deterministic. An empty set is valid; a value that requires at least one path
 * checks that itself.
 */
public final class ZookeeperPathSet extends AbstractSet<ZookeeperPath> {

    private final NavigableSet<ZookeeperPath> paths;

    /**
     * Creates a set from the given paths. Duplicates are removed and the result is sorted.
     *
     * @param paths absolute znode paths
     */
    public ZookeeperPathSet(Collection<ZookeeperPath> paths) {
        if (paths == null) {
            throw new IllegalArgumentException("A path set requires a path collection");
        }
        TreeSet<ZookeeperPath> sorted = new TreeSet<>();
        for (ZookeeperPath path : paths) {
            if (path == null) {
                throw new IllegalArgumentException("A path set must not contain a null path");
            }
            sorted.add(path);
        }
        this.paths = Collections.unmodifiableNavigableSet(sorted);
    }

    /**
     * Adopts an already sorted set. The caller must not mutate the set afterward.
     *
     * @param paths sorted absolute paths
     */
    ZookeeperPathSet(NavigableSet<ZookeeperPath> paths) {
        this.paths = Collections.unmodifiableNavigableSet(paths);
    }

    /**
     * Returns a set with the given path added.
     *
     * @param path absolute znode path
     * @return this set when the path is already present, a new set otherwise
     */
    public ZookeeperPathSet with(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A path set requires a path");
        }
        if (paths.contains(path)) {
            return this;
        }
        TreeSet<ZookeeperPath> extended = new TreeSet<>(paths);
        extended.add(path);
        return new ZookeeperPathSet(extended);
    }

    /**
     * Returns a set without the given path.
     *
     * @param path absolute znode path
     * @return this set when the path is absent, a new set otherwise
     */
    public ZookeeperPathSet without(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A path set requires a path");
        }
        if (!paths.contains(path)) {
            return this;
        }
        TreeSet<ZookeeperPath> reduced = new TreeSet<>(paths);
        reduced.remove(path);
        return new ZookeeperPathSet(reduced);
    }

    /**
     * Returns a set with all given paths added.
     *
     * @param more paths to add
     * @return this set when there is nothing to add, a new set otherwise
     */
    public ZookeeperPathSet plus(Collection<ZookeeperPath> more) {
        if (more == null) {
            throw new IllegalArgumentException("A path set requires a path collection");
        }
        TreeSet<ZookeeperPath> extended = null;
        for (ZookeeperPath path : more) {
            if (path == null) {
                throw new IllegalArgumentException("A path set must not contain a null path");
            }
            if (extended == null) {
                if (paths.contains(path)) {
                    continue;
                }
                extended = new TreeSet<>(paths);
            }
            extended.add(path);
        }
        return extended == null ? this : new ZookeeperPathSet(extended);
    }

    /**
     * Returns a set without the given paths.
     *
     * @param more paths to remove
     * @return this set when there is nothing to remove, a new set otherwise
     */
    public ZookeeperPathSet minus(Collection<ZookeeperPath> more) {
        if (more == null) {
            throw new IllegalArgumentException("A path set requires a path collection");
        }
        TreeSet<ZookeeperPath> reduced = null;
        for (ZookeeperPath path : more) {
            if (path == null) {
                throw new IllegalArgumentException("A path set must not contain a null path");
            }
            if (reduced == null) {
                if (!paths.contains(path)) {
                    continue;
                }
                reduced = new TreeSet<>(paths);
            }
            reduced.remove(path);
        }
        return reduced == null ? this : new ZookeeperPathSet(reduced);
    }

    /**
     * Returns whether the set contains an ancestor of the given path.
     * <p>
     * The path itself does not count: the check is strict. The server root is handled explicitly,
     * because {@link ZookeeperPath#ancestors()} excludes it from the ancestor chain.
     *
     * @param path absolute znode path
     * @return {@code true} when a strict ancestor is present
     */
    public boolean containsAncestorOf(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A path set lookup requires a path");
        }
        if (!path.isRoot() && !paths.isEmpty() && paths.first().isRoot()) {
            return true;
        }
        for (ZookeeperPath ancestor : path.ancestors()) {
            if (paths.contains(ancestor)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the paths that have no ancestor in the same set.
     * <p>
     * The result is the minimal representation of a removed forest: the descendants of a removed
     * path are implied by their parent, so they do not need a separate entry.
     *
     * @return immutable set of topmost paths
     */
    public ZookeeperPathSet topmost() {
        TreeSet<ZookeeperPath> result = new TreeSet<>();
        List<ZookeeperPath> ancestors = new ArrayList<>();
        for (ZookeeperPath path : paths) {
            while (!ancestors.isEmpty()
                    && !path.isDescendantOf(ancestors.get(ancestors.size() - 1))) {
                ancestors.remove(ancestors.size() - 1);
            }
            if (ancestors.isEmpty()) {
                result.add(path);
            }
            ancestors.add(path);
        }
        return new ZookeeperPathSet(result);
    }

    /**
     * Returns the paths in textual order.
     *
     * @return immutable sorted path list
     */
    public List<ZookeeperPath> asList() {
        return List.copyOf(paths);
    }

    /**
     * Returns the paths top-down: shallower paths first, then by textual value.
     *
     * @return immutable path list
     */
    public List<ZookeeperPath> byDepth() {
        List<List<ZookeeperPath>> levels = depthLevels();
        List<ZookeeperPath> ordered = new ArrayList<>(paths.size());
        for (List<ZookeeperPath> level : levels) {
            if (level != null) {
                ordered.addAll(level);
            }
        }
        return Collections.unmodifiableList(ordered);
    }

    /**
     * Returns the paths bottom-up: deeper paths first, then by reverse textual value.
     *
     * @return immutable path list
     */
    public List<ZookeeperPath> byDepthReversed() {
        List<List<ZookeeperPath>> levels = depthLevels();
        List<ZookeeperPath> ordered = new ArrayList<>(paths.size());
        for (int i = levels.size() - 1; i >= 0; i--) {
            List<ZookeeperPath> level = levels.get(i);
            if (level == null) {
                continue;
            }
            for (int j = level.size() - 1; j >= 0; j--) {
                ordered.add(level.get(j));
            }
        }
        return Collections.unmodifiableList(ordered);
    }

    private List<List<ZookeeperPath>> depthLevels() {
        List<List<ZookeeperPath>> levels = new ArrayList<>();
        for (ZookeeperPath path : paths) {
            int depth = path.depth();
            while (levels.size() <= depth) {
                levels.add(null);
            }
            List<ZookeeperPath> level = levels.get(depth);
            if (level == null) {
                level = new ArrayList<>();
                levels.set(depth, level);
            }
            level.add(path);
        }
        return levels;
    }

    @Override
    @SuppressWarnings("NullableProblems")
    public Iterator<ZookeeperPath> iterator() {
        return paths.iterator();
    }

    @Override
    public int size() {
        return paths.size();
    }

    @Override
    public boolean isEmpty() {
        return paths.isEmpty();
    }

    @Override
    public boolean contains(Object candidate) {
        return candidate instanceof ZookeeperPath path && paths.contains(path);
    }

    @Override
    public String toString() {
        return paths.toString();
    }
}
