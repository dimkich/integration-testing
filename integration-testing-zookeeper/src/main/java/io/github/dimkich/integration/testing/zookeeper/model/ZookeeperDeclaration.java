package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Validated declared state of a managed subtree.
 * <p>
 * Every declared path is checked against the managed root and the managed path policy. Missing
 * ancestors are added as implicit parent nodes, so a declaration can create a deep path without
 * listing every parent. An ephemeral node cannot have declared descendants.
 * <p>
 * The declared nodes are kept in path order. The explicit and implicit parts are exposed as
 * separate path sets, so a caller does not have to inspect a flag to distinguish a declared node
 * from an automatically added parent.
 * <p>
 * The aggregate is a pure model value: the only infrastructure dependency is the narrow
 * {@link ZookeeperPathPolicy} port used by the {@link ZookeeperScope} to check whether a path is
 * managed.
 */
public class ZookeeperDeclaration {

    private final ZookeeperNodeMap<ZookeeperDeclaredNode> nodes;
    @Getter
    private final ZookeeperPathSet paths;
    private final ZookeeperPathSet explicitPaths;
    private final ZookeeperPathSet implicitPaths;

    /**
     * Resolves and validates a declaration.
     *
     * @param declared declared state, may be {@code null}
     * @param scope    managed area of the connection
     */
    public ZookeeperDeclaration(Map<Object, Object> declared, ZookeeperScope scope) {
        if (scope == null) {
            throw new IllegalArgumentException("A declaration requires a managed scope");
        }
        Map<ZookeeperPath, ZookeeperDeclaredNode> all = new TreeMap<>();
        TreeSet<ZookeeperPath> explicit = new TreeSet<>();
        TreeSet<ZookeeperPath> implicit = new TreeSet<>();
        if (declared != null) {
            for (Map.Entry<Object, Object> entry : declared.entrySet()) {
                ZookeeperPath path = resolvePath(entry.getKey(), scope);
                all.put(path, new ZookeeperDeclaredNode(path, toNode(entry.getValue()), true));
                explicit.add(path);
            }
        }
        for (ZookeeperPath path : explicit) {
            addImplicitAncestors(path, all, implicit, scope);
        }
        this.nodes = new ZookeeperNodeMap<>(all);
        this.paths = nodes.paths();
        this.explicitPaths = new ZookeeperPathSet(explicit);
        this.implicitPaths = new ZookeeperPathSet(implicit);
    }

    /**
     * Returns the declared nodes in path order.
     *
     * @return declared nodes
     */
    public Collection<ZookeeperDeclaredNode> getNodes() {
        return nodes.values();
    }

    /**
     * Returns the paths that were declared directly.
     *
     * @return immutable sorted explicit paths
     */
    public ZookeeperPathSet explicitPaths() {
        return explicitPaths;
    }

    /**
     * Returns the ancestors that were added as implicit parent nodes.
     *
     * @return immutable sorted implicit paths
     */
    public ZookeeperPathSet implicitPaths() {
        return implicitPaths;
    }

    /**
     * Returns whether the declaration has no nodes.
     *
     * @return {@code true} when the declaration is empty
     */
    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    /**
     * Returns whether the path is declared.
     *
     * @param path absolute znode path
     * @return {@code true} when the path is declared
     */
    public boolean contains(ZookeeperPath path) {
        return nodes.containsKey(path);
    }

    private void addImplicitAncestors(ZookeeperPath path,
                                      Map<ZookeeperPath, ZookeeperDeclaredNode> all,
                                      TreeSet<ZookeeperPath> implicit, ZookeeperScope scope) {
        String value = path.value();
        int index = value.lastIndexOf('/');
        while (index > 0) {
            ZookeeperPath ancestor = new ZookeeperPath(value.substring(0, index));
            // Only ancestors below the managed root are implicit nodes. The root is the boundary
            // and its own parents are outside the managed subtree: adding them would make the
            // plan create znodes above the root and fail with NodeExists. All higher ancestors
            // are prefixes of this one, so the first outside path ends the walk.
            if (!scope.contains(ancestor)) {
                break;
            }
            ZookeeperDeclaredNode parent = all.get(ancestor);
            if (parent != null) {
                if (parent.isEphemeral()) {
                    throw new IllegalStateException("Ephemeral ZooKeeper node '"
                            + parent.path() + "' cannot have declared descendants: '" + path + "'");
                }
            } else {
                all.put(ancestor, new ZookeeperDeclaredNode(ancestor, new ZookeeperNode(), false));
                implicit.add(ancestor);
            }
            index = value.lastIndexOf('/', index - 1);
        }
    }

    private ZookeeperPath resolvePath(Object key, ZookeeperScope scope) {
        if (!(key instanceof String text)) {
            throw new IllegalStateException("ZooKeeper node key must be a string path, got "
                    + (key == null ? "null" : key.getClass().getName()));
        }
        ZookeeperPath path = new ZookeeperPath(text);
        scope.requireManaged(path);
        return path;
    }

    private ZookeeperNode toNode(Object value) {
        if (value == null) {
            return new ZookeeperNode();
        }
        if (value instanceof ZookeeperNode node) {
            return node;
        }
        return new ZookeeperNode(value);
    }
}
