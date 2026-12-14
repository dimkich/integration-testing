package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * Builds reconciliation plans for one managed subtree.
 * <p>
 * The planner compares a tree with an apply request and returns mutations. It is a stateless
 * instance collaborator: the seeder owns one and the model probe can build a plan without a
 * static helper. The request carries the complete declaration, the entries to write and the apply
 * mode, so the planner does not have to reconstruct their combination.
 */
public class ZookeeperPlanner {

    /**
     * Builds a reconciliation plan.
     *
     * @param current current snapshot; complete for a full apply, partial for an additive one
     * @param request declared state, entries to apply and apply mode
     * @param serde   path-aware node serde
     * @return ordered plan, empty when the tree already matches the declaration
     */
    public ZookeeperPlan reconcile(ZookeeperSnapshot current, ZookeeperApplyRequest request,
                                   ZookeeperNodeSerde serde) {
        if (request == null) {
            throw new IllegalArgumentException("A reconciliation requires an apply request");
        }
        if (!current.isComplete() && request.isAuthoritative()) {
            throw new IllegalStateException("A full ZooKeeper apply requires a complete tree");
        }
        ZookeeperDeclaration declaration = request.declared();
        ZookeeperDeclaration nodesToApply = request.nodesToApply();
        List<ZookeeperMutation> mutations = new ArrayList<>();
        checkRoot(current, mutations);
        TreeSet<ZookeeperPath> deletes = new TreeSet<>();
        if (request.isAuthoritative()) {
            for (ZookeeperPath path : current.managedPaths()) {
                if (!declaration.contains(path)) {
                    deletes.add(path);
                }
            }
        }
        List<ZookeeperMutation> writes = new ArrayList<>();
        for (ZookeeperDeclaredNode node : writeOrder(nodesToApply.getNodes())) {
            ZookeeperRawNode existing = current.getRawNode(node.path());
            if (existing == null) {
                writes.add(create(node, serde));
                continue;
            }
            if (existing.ephemeral() != node.isEphemeral()) {
                if (!node.isExplicit()) {
                    continue;
                }
                deletes.add(node.path());
                writes.add(create(node, serde));
                continue;
            }
            if (!node.isExplicit()) {
                continue;
            }
            byte[] data = serde.write(node.path(), node.node());
            if (!Arrays.equals(existing.data(), data)) {
                writes.add(new ZookeeperMutation.Update(node.path(), data, node.isEphemeral()));
            }
        }
        for (ZookeeperPath path : deleteOrder(deletes)) {
            mutations.add(new ZookeeperMutation.Delete(path));
        }
        mutations.addAll(writes);
        return new ZookeeperPlan(mutations);
    }

    /**
     * Builds a plan that removes every managed node below the root. The root itself is kept.
     *
     * @param current complete current snapshot
     * @return ordered delete plan
     */
    public ZookeeperPlan clear(ZookeeperSnapshot current) {
        List<ZookeeperMutation> mutations = new ArrayList<>();
        for (ZookeeperPath path : deleteOrder(current.managedPaths())) {
            mutations.add(new ZookeeperMutation.Delete(path));
        }
        return new ZookeeperPlan(mutations);
    }

    private void checkRoot(ZookeeperSnapshot current, List<ZookeeperMutation> mutations) {
        if (current.hasRoot()) {
            if (current.isRootEphemeral()) {
                throw new IllegalStateException("Managed ZooKeeper root '" + current.rootPath()
                        + "' is ephemeral and cannot hold declared nodes");
            }
            return;
        }
        if (!current.isServerRoot()) {
            mutations.add(new ZookeeperMutation.Create(current.rootPath(), null, false, false));
        }
    }

    private ZookeeperMutation create(ZookeeperDeclaredNode node, ZookeeperNodeSerde serde) {
        byte[] data = node.isExplicit() ? serde.write(node.path(), node.node()) : null;
        return new ZookeeperMutation.Create(node.path(), data, node.isEphemeral(),
                node.isExplicit());
    }

    private Collection<ZookeeperDeclaredNode> writeOrder(Collection<ZookeeperDeclaredNode> nodes) {
        // The declaration iterates in path order. When its depths are already non-decreasing, the
        // path order is the top-down plan order and no grouping is needed.
        int previousDepth = -1;
        for (ZookeeperDeclaredNode node : nodes) {
            int depth = node.path().depth();
            if (depth < previousDepth) {
                return groupedWriteOrder(nodes);
            }
            previousDepth = depth;
        }
        return nodes;
    }

    private List<ZookeeperDeclaredNode> groupedWriteOrder(
            Collection<ZookeeperDeclaredNode> nodes) {
        // Grouping by depth keeps the plan order top-down without comparing paths again.
        List<List<ZookeeperDeclaredNode>> levels = new ArrayList<>();
        for (ZookeeperDeclaredNode node : nodes) {
            int depth = node.path().depth();
            while (levels.size() <= depth) {
                levels.add(null);
            }
            List<ZookeeperDeclaredNode> level = levels.get(depth);
            if (level == null) {
                level = new ArrayList<>();
                levels.set(depth, level);
            }
            level.add(node);
        }
        List<ZookeeperDeclaredNode> ordered = new ArrayList<>(nodes.size());
        for (List<ZookeeperDeclaredNode> level : levels) {
            if (level != null) {
                ordered.addAll(level);
            }
        }
        return ordered;
    }

    private List<ZookeeperPath> deleteOrder(ZookeeperPathSet paths) {
        return paths.byDepthReversed();
    }

    private List<ZookeeperPath> deleteOrder(TreeSet<ZookeeperPath> paths) {
        return new ZookeeperPathSet(paths).byDepthReversed();
    }
}
