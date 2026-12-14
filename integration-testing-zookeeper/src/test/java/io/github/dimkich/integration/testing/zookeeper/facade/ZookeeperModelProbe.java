package io.github.dimkich.integration.testing.zookeeper.facade;

import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperRootResolver;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyRequest;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyResult;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperBaseline;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChange;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChangeSource;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperCoverage;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperDeclaration;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperEventKind;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperEventLedger;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeMap;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeVanishedException;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathPolicy;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlanner;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReadMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRefresh;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperStateCache;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTree;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeAssembly;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeSource;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import lombok.RequiredArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test probe of path normalization, the managed root boundary and node equality.
 * <p>
 * The probe calls the production value objects directly, so an XML case can cover the
 * validation branches that the regular test lifecycle never triggers.
 */
@RequiredArgsConstructor
@SuppressWarnings({"DataFlowIssue", "EqualsWithItself", "EqualsBetweenInconvertibleTypes",
        "SuspiciousMethodCalls"})
public class ZookeeperModelProbe {

    private final ZookeeperNodeSerde codec;
    private final ZookeeperPathPolicy policy;
    private final ZookeeperReservedPaths reservedPaths;
    private final ZookeeperRootResolver rootResolver;
    private final ZookeeperPlanner planner = new ZookeeperPlanner();

    /**
     * Normalizes a configured root path.
     *
     * @param root configured root path
     * @return normalized path or the simple name of the failure
     */
    public String normalizeRoot(String root) {
        try {
            return rootResolver.resolve(root).path().value();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks the server root boundary against a descendant and against itself.
     *
     * @return {@code <descendant>,<root>} flags
     */
    public String serverRootContains() {
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/"));
        return root.contains(new ZookeeperPath("/test")) + ","
                + root.contains(new ZookeeperPath("/"));
    }

    /**
     * Declares a node inside the reserved subtree while the managed root is the server root.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String declareReserved() {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put(reservedPaths.getSystem().child("probe").value(), "value");
        try {
            new ZookeeperDeclaration(declared,
                    new ZookeeperScope(new ZookeeperRoot(new ZookeeperPath("/")), policy));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Compares a node with itself and with an equal value.
     *
     * @return {@code ok} when identity, value equality and hash equality hold
     */
    public String nodeEquality() {
        ZookeeperNode node = new ZookeeperNode("value");
        ZookeeperNode same = new ZookeeperNode("value");
        return node.equals(node) && node.equals(same) && node.hashCode() == same.hashCode()
                ? "ok" : "different";
    }

    /**
     * Compares a node with a different data value, a different mode and a foreign type.
     *
     * @return {@code ok} when all comparisons are unequal
     */
    public String nodeInequality() {
        ZookeeperNode node = new ZookeeperNode("value");
        return !node.equals(new ZookeeperNode("other"))
                && !node.equals(new ZookeeperNode("value", true))
                && !node.equals("value") ? "ok" : "different";
    }

    /**
     * Removes a path that is absent from the tree while a lexicographically greater sibling exists.
     * <p>
     * The scan of the sorted node map must stop at the sibling instead of removing it.
     *
     * @return remaining node count
     */
    public String removeAbsentSubtree() {
        ZookeeperRoot testRoot = new ZookeeperRoot(new ZookeeperPath("/test"));
        Map<ZookeeperPath, ZookeeperRawNode> nodes = new LinkedHashMap<>();
        nodes.put(new ZookeeperPath("/test/b"), new ZookeeperRawNode(null, false));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false), nodes), codec);
        return "nodes=" + snapshot.removeSubtrees(
                new ZookeeperPathSet(Set.of(new ZookeeperPath("/test/a")))).size();
    }

    /**
     * Checks the edge cases of path validation and parent/child construction.
     *
     * @return validation flags and constructed paths
     */
    public String pathEdges() {
        return "null=" + valid(null)
                + ",root=" + new ZookeeperPath("/").isZnode()
                + ",trailing=" + valid("/test/")
                + ",relative=" + valid("relative")
                + ",dot=" + valid("/test/./x")
                + ",child=" + new ZookeeperPath("/").child("a")
                + ",parentRoot=" + new ZookeeperPath("/a").parent()
                + ",parent=" + new ZookeeperPath("/a/b").parent();
    }

    /**
     * Checks the value-object behaviour of a path: znode flag, root navigation, child validation
     * and descendant rules.
     *
     * @return flags and constructed paths
     */
    public String pathObjectEdges() {
        ZookeeperPath root = new ZookeeperPath("/");
        ZookeeperPath child = new ZookeeperPath("/a");
        int invalidChildren = 0;
        for (String name : new String[]{null, "", "a/b", "a\0b", ".", ".."}) {
            try {
                child.child(name);
            } catch (IllegalStateException e) {
                invalidChildren++;
            }
        }
        return "znode=" + child.isZnode() + ",rootZnode=" + root.isZnode()
                + ",rootParent=" + root.parent()
                + ",rootDepth=" + root.depth()
                + ",child=" + child.child("b")
                + ",self=" + child.isDescendantOf(child)
                + ",nullAncestor=" + child.isDescendantOf(null)
                + ",invalidChildren=" + invalidChildren;
    }

    /**
     * Checks the reserved subtrees and their descendants.
     *
     * @return reserved flags
     */
    public String reservedPaths() {
        return "system=" + reservedPaths.contains(reservedPaths.getSystem())
                + ",systemChild=" + reservedPaths.contains(reservedPaths.getSystem().child("probe"))
                + ",framework=" + reservedPaths.contains(reservedPaths.getFramework())
                + ",frameworkChild=" + reservedPaths.contains(
                        reservedPaths.getFramework().child("probe"))
                + ",other=" + reservedPaths.contains(new ZookeeperPath("/test"));
    }

    /**
     * Checks the managed root boundary for a non-server root.
     *
     * @return containment flags
     */
    public String rootEdges() {
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/test"));
        return "inside=" + root.contains(new ZookeeperPath("/test/child"))
                + ",self=" + root.contains(new ZookeeperPath("/test"))
                + ",outside=" + root.contains(new ZookeeperPath("/other"));
    }

    /**
     * Checks an absent tree of the server root: no root mode and no root creation in a plan.
     *
     * @return flags of the absent tree and the empty reconciliation plan
     */
    public String treeEdges() {
        ZookeeperRoot serverRoot = new ZookeeperRoot(new ZookeeperPath("/"));
        ZookeeperSnapshot absent = new ZookeeperSnapshot(new ZookeeperTree(serverRoot), codec);
        ZookeeperDeclaration empty = new ZookeeperDeclaration(Map.of(),
                new ZookeeperScope(serverRoot, policy));
        ZookeeperApplyRequest request = new ZookeeperApplyRequest(empty, empty,
                ZookeeperApplyMode.FULL);
        ZookeeperPlan plan = planner.reconcile(absent, request, codec);
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/server/leaf", "value");
        ZookeeperDeclaration serverDeclaration = new ZookeeperDeclaration(declared,
                new ZookeeperScope(serverRoot, policy));
        Map<Object, Object> plannerDeclared = new LinkedHashMap<>();
        plannerDeclared.put("/test/planner/deep/leaf", "deep");
        plannerDeclared.put("/test/planner/top", "top");
        ZookeeperDeclaration plannerDeclaration = new ZookeeperDeclaration(plannerDeclared,
                new ZookeeperScope(serverRoot, policy));
        ZookeeperApplyRequest plannerRequest = new ZookeeperApplyRequest(plannerDeclaration,
                plannerDeclaration, ZookeeperApplyMode.FULL);
        ZookeeperPlan groupedPlan = planner.reconcile(absent, plannerRequest, codec);
        return "ephemeral=" + absent.isRootEphemeral() + ",planEmpty=" + plan.isEmpty()
                + ",serverImplicit=" + serverDeclaration.implicitPaths().size()
                + ",groupedPlan=" + groupedPlan.mutations().size();
    }

    /**
     * Declares a node under a root that is not a direct child of the server root.
     * <p>
     * The implicit ancestors above the managed root must not become declared nodes; otherwise the
     * plan tries to create znodes outside the managed subtree.
     *
     * @return declared path count and whether a path lies outside the root
     */
    public String deepRootDeclaration() {
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/test/deep/root"));
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/deep/root/a/b", "value");
        ZookeeperDeclaration declaration = new ZookeeperDeclaration(declared,
                new ZookeeperScope(root, policy));
        boolean outside = declaration.getPaths().stream().anyMatch(path -> !root.contains(path));
        return "paths=" + declaration.getPaths().size()
                + ",explicit=" + declaration.explicitPaths().size()
                + ",implicit=" + declaration.implicitPaths().size()
                + ",outside=" + outside;
    }

    /**
     * Checks that a NUL character is rejected before the ZooKeeper client validates the path.
     *
     * @return {@code nul=false}
     */
    public String nulPath() {
        return "nul=" + valid("/test/nul\0path");
    }

    /**
     * Checks a null declaration map and a null declaration key.
     *
     * @return the empty declaration result and the rejected null key
     */
    public String declarationNulls() {
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/test"));
        ZookeeperScope scope = new ZookeeperScope(root, policy);
        ZookeeperDeclaration empty = new ZookeeperDeclaration(null, scope);
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put(null, "value");
        try {
            new ZookeeperDeclaration(declared, scope);
            return "empty=" + empty.isEmpty() + ",nullKey=accepted";
        } catch (IllegalStateException e) {
            return "empty=" + empty.isEmpty() + ",nullKey=" + e.getClass().getSimpleName();
        }
    }

    /**
     * Checks the null guards of the root boundary and the reserved paths.
     *
     * @return rejected root path and non-reserved null result
     */
    public String nullGuards() {
        String nullRoot;
        try {
            new ZookeeperRoot(null);
            nullRoot = "accepted";
        } catch (IllegalStateException e) {
            nullRoot = e.getClass().getSimpleName();
        }
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/test"));
        return "nullRoot=" + nullRoot + ",nullCandidate=" + root.contains(null)
                + ",nullReserved=" + reservedPaths.contains(null);
    }

    /**
     * Checks that a mutation of every kind without a path is rejected.
     *
     * @return number of rejected mutations
     */
    public String mutationGuard() {
        int rejected = 0;
        try {
            new ZookeeperMutation.Create(null, null, false, false);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
        try {
            new ZookeeperMutation.Update(null, null, false);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
        try {
            new ZookeeperMutation.Delete(null);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
        return "rejected=" + rejected;
    }

    /**
     * Checks two-character path segments that start with a dot.
     *
     * @return validity of a dot name, a trailing dot, a parent segment and the parent root
     */
    public String pathSegmentEdges() {
        return "dotName=" + valid("/.a")
                + ",trailingDot=" + valid("/a.")
                + ",parent=" + valid("/a/..")
                + ",parentRoot=" + valid("/..");
    }

    /**
     * Checks that a changed result cannot be created without a changed path.
     *
     * @return the rejected constructor result
     */
    public String changedGuard() {
        try {
            new ZookeeperChange.Changed(new ZookeeperPathSet(Set.of()));
            return "accepted";
        } catch (IllegalArgumentException e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks the change states and the empty path guards.
     *
     * @return unchanged flag and the rejected empty changed and deleted results
     */
    public String changeSetEdges() {
        boolean unchanged = new ZookeeperChange.Unchanged().isUnchanged();
        String changed;
        try {
            new ZookeeperChange.Changed(new ZookeeperPathSet(Set.of()));
            changed = "accepted";
        } catch (IllegalArgumentException e) {
            changed = e.getClass().getSimpleName();
        }
        String deleted;
        try {
            new ZookeeperChange.Deleted(new ZookeeperPathSet(Set.of()));
            deleted = "accepted";
        } catch (IllegalArgumentException e) {
            deleted = e.getClass().getSimpleName();
        }
        return "unchanged=" + unchanged + ",changed=" + changed + ",deleted=" + deleted;
    }

    /**
     * Removes a subtree from a snapshot while a sibling shares the textual prefix.
     *
     * @return node counts before and after the removal
     */
    public String snapshotRemoval() {
        ZookeeperRoot testRoot = testRoot();
        Map<ZookeeperPath, ZookeeperRawNode> nodes = new LinkedHashMap<>();
        nodes.put(new ZookeeperPath("/test/a"), raw("parent"));
        nodes.put(new ZookeeperPath("/test/a/child"), raw("child"));
        nodes.put(new ZookeeperPath("/test/aa"), raw("sibling"));
        nodes.put(new ZookeeperPath("/test/a0"), raw("sibling"));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, nodes), codec);
        ZookeeperSnapshot remaining = snapshot.removeSubtrees(
                new ZookeeperPathSet(Set.of(new ZookeeperPath("/test/a"))));
        return "initial=" + snapshot.size() + ",remaining=" + remaining.size();
    }

    /**
     * Removes the managed root from a snapshot.
     *
     * @return the empty size and the absent raw tree flag
     */
    public String snapshotRootRemoval() {
        ZookeeperRoot testRoot = testRoot();
        Map<ZookeeperPath, ZookeeperRawNode> nodes = new LinkedHashMap<>();
        nodes.put(new ZookeeperPath("/test/a"), raw("value"));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, nodes), codec);
        ZookeeperSnapshot remaining = snapshot.removeSubtrees(
                new ZookeeperPathSet(Set.of(testRoot.path())));
        return "size=" + remaining.size() + ",absent=" + remaining.isAbsent();
    }

    /**
     * Merges changed, added and kept nodes into a snapshot.
     *
     * @return merged size and the data of every affected path
     */
    public String snapshotMerge() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath changed = new ZookeeperPath("/test/a");
        ZookeeperPath added = new ZookeeperPath("/test/new");
        ZookeeperPath kept = new ZookeeperPath("/test/keep");
        Map<ZookeeperPath, ZookeeperRawNode> currentNodes = new LinkedHashMap<>();
        currentNodes.put(changed, raw("old"));
        currentNodes.put(kept, raw("keep"));
        Map<ZookeeperPath, ZookeeperRawNode> partialNodes = new LinkedHashMap<>();
        partialNodes.put(changed, raw("new"));
        partialNodes.put(added, raw("new"));
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(changed, added));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, currentNodes), codec);
        ZookeeperSnapshot merged = snapshot.updatedBy(partialTree(testRoot, partialNodes, paths),
                codec);
        if (merged == null) {
            return "null";
        }
        ZookeeperSnapshot repeated = merged.updatedBy(
                partialTree(testRoot, partialNodes, paths), codec);
        return "size=" + merged.size()
                + ",a=" + data(merged, changed)
                + ",new=" + data(merged, added)
                + ",keep=" + data(merged, kept)
                + ",samePartial=" + (repeated == merged);
    }

    /**
     * Merges a partial result with a deleted subtree.
     *
     * @return remaining size and the absent deletion flag
     */
    public String snapshotMergeRemoval() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath deleted = new ZookeeperPath("/test/a");
        ZookeeperPath kept = new ZookeeperPath("/test/keep");
        Map<ZookeeperPath, ZookeeperRawNode> currentNodes = new LinkedHashMap<>();
        currentNodes.put(deleted, raw("parent"));
        currentNodes.put(new ZookeeperPath("/test/a/child"), raw("child"));
        currentNodes.put(kept, raw("keep"));
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(deleted));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, currentNodes), codec);
        ZookeeperSnapshot merged = snapshot.updatedBy(
                partialTree(testRoot, Map.of(), paths), codec);
        if (merged == null) {
            return "null";
        }
        return "size=" + merged.size() + ",deleted=" + (merged.getNode(deleted) == null);
    }

    /**
     * Checks the delete-only and absent-partial branches of a snapshot merge.
     *
     * @return sizes after the delete-only and the absent-partial merges
     */
    public String snapshotMergeEdges() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath deleted = new ZookeeperPath("/test/a");
        ZookeeperPath kept = new ZookeeperPath("/test/keep");
        Map<ZookeeperPath, ZookeeperRawNode> currentNodes = new LinkedHashMap<>();
        currentNodes.put(deleted, raw("parent"));
        currentNodes.put(new ZookeeperPath("/test/a/child"), raw("child"));
        currentNodes.put(kept, raw("keep"));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, currentNodes), codec);
        ZookeeperSnapshot deleteOnly = snapshot.removeSubtrees(
                new ZookeeperPathSet(Set.of(deleted)));
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(deleted));
        ZookeeperSnapshot absent = snapshot.updatedBy(
                new ZookeeperTree(testRoot, null, Map.of(), new ZookeeperCoverage.Partial(paths)),
                codec);
        if (absent == null) {
            return "null";
        }
        ZookeeperPath first = new ZookeeperPath("/test/two-first");
        ZookeeperPath second = new ZookeeperPath("/test/two-second");
        Map<ZookeeperPath, ZookeeperRawNode> twoNodes = new LinkedHashMap<>();
        twoNodes.put(first, raw("first"));
        twoNodes.put(second, raw("second"));
        ZookeeperSnapshot twoSnapshot = new ZookeeperSnapshot(tree(testRoot, twoNodes), codec);
        Map<ZookeeperPath, ZookeeperRawNode> twoPartial = new LinkedHashMap<>();
        twoPartial.put(first, raw("new-first"));
        twoPartial.put(second, raw("new-second"));
        ZookeeperSnapshot twoMerged = twoSnapshot.updatedBy(partialTree(testRoot, twoPartial,
                new ZookeeperPathSet(Set.of(first, second))), codec);
        if (twoMerged == null) {
            return "null";
        }
        return "deleteOnly=" + deleteOnly.size() + ",absent=" + absent.size()
                + ",two=" + twoMerged.size();
    }

    /**
     * Checks that a partial merge refreshes the logical root only when its raw data changed.
     *
     * @return logical root after an unchanged, changed and appeared root
     */
    public String snapshotRootMerge() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath changed = new ZookeeperPath("/test/root-merge");
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(changed));
        ZookeeperSnapshot kept = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), Map.of(changed, raw("old"))), codec);
        ZookeeperSnapshot keptMerged = kept.updatedBy(
                partialTree(testRoot, raw("root"), Map.of(changed, raw("new")), paths), codec);
        ZookeeperSnapshot changedRoot = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("old"), Map.of(changed, raw("old"))), codec);
        ZookeeperSnapshot changedMerged = changedRoot.updatedBy(
                partialTree(testRoot, raw("new"), Map.of(changed, raw("new")), paths), codec);
        ZookeeperSnapshot appeared = new ZookeeperSnapshot(new ZookeeperTree(testRoot), codec);
        ZookeeperSnapshot appearedMerged = appeared.updatedBy(
                partialTree(testRoot, raw("new"), Map.of(changed, raw("new")), paths), codec);
        ZookeeperSnapshot modeChanged = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), Map.of(changed, raw("old"))), codec);
        ZookeeperSnapshot modeMerged = modeChanged.updatedBy(
                partialTree(testRoot,
                        new ZookeeperRawNode("root".getBytes(StandardCharsets.UTF_8), true),
                        Map.of(changed, raw("new")), paths), codec);
        ZookeeperPathSet rootOnly = new ZookeeperPathSet(Set.of(testRoot.path()));
        ZookeeperSnapshot rootOnlyMerged = kept.updatedBy(
                partialTree(testRoot, raw("root"), Map.of(), rootOnly), codec);
        ZookeeperSnapshot rootChanged = kept.updatedBy(
                partialTree(testRoot, raw("new-root"), Map.of(changed, raw("old")), paths), codec);
        return "kept=" + keptMerged.getRootNode().getData()
                + ",changed=" + changedMerged.getRootNode().getData()
                + ",appeared=" + appearedMerged.getRootNode().getData()
                + ",mode=" + modeMerged.getRootNode().isEphemeral()
                + ",rootOnly=" + rootOnlyMerged.size() + "," + rootOnlyMerged.isComplete()
                + ",rootChanged=" + rootChanged.getRootNode().getData();
    }

    /**
     * Checks that a partial merge with a missing parent requires a full read.
     *
     * @return whether the merge returned {@code null}
     */
    public String snapshotMergeMissingParent() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath child = new ZookeeperPath("/test/missing/child");
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, Map.of()), codec);
        Map<ZookeeperPath, ZookeeperRawNode> partialNodes = new LinkedHashMap<>();
        partialNodes.put(child, raw("value"));
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(child));
        ZookeeperSnapshot merged = snapshot.updatedBy(
                partialTree(testRoot, new ZookeeperRawNode(null, false), partialNodes, paths), codec);
        return "fullRead=" + (merged == null);
    }

    /**
     * Checks that an absent managed root yields an empty snapshot.
     *
     * @return snapshot size and the absent tree flag
     */
    public String snapshotAbsent() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(new ZookeeperTree(testRoot), codec);
        ZookeeperSnapshot same = snapshot.updatedBy(new ZookeeperTree(testRoot), codec);
        ZookeeperSnapshot rooted = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), Map.of()), codec);
        ZookeeperSnapshot emptied = rooted.updatedBy(new ZookeeperTree(testRoot), codec);
        return "size=" + snapshot.size() + ",absent=" + snapshot.isAbsent()
                + ",sameAbsent=" + (same == snapshot) + ",rootedAbsent=" + emptied.size();
    }

    /**
     * Checks that a partial merge deserializes only the changed paths.
     *
     * @return number of serde reads during the merge
     */
    public String snapshotReadsChangedOnly() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath changed = new ZookeeperPath("/test/a");
        ZookeeperPath kept = new ZookeeperPath("/test/keep");
        int[] reads = {0};
        ZookeeperNodeSerde counting = new ZookeeperNodeSerde() {
            @Override
            public ZookeeperNode read(ZookeeperPath path, ZookeeperRawNode raw) {
                reads[0]++;
                return codec.read(path, raw);
            }

            @Override
            public byte[] write(ZookeeperPath path, ZookeeperNode node) {
                return codec.write(path, node);
            }
        };
        Map<ZookeeperPath, ZookeeperRawNode> currentNodes = new LinkedHashMap<>();
        currentNodes.put(changed, raw("old"));
        currentNodes.put(kept, raw("keep"));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, currentNodes), counting);
        reads[0] = 0;
        ZookeeperPathSet paths = new ZookeeperPathSet(Set.of(changed, kept));
        Map<ZookeeperPath, ZookeeperRawNode> partialNodes = new LinkedHashMap<>();
        partialNodes.put(changed, raw("new"));
        partialNodes.put(kept, raw("keep"));
        snapshot.updatedBy(partialTree(testRoot, new ZookeeperRawNode(null, false),
                partialNodes, paths), counting);
        int partialReads = reads[0];
        reads[0] = 0;
        snapshot.updatedBy(new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false),
                partialNodes), counting);
        int fullReads = reads[0];
        reads[0] = 0;
        ZookeeperSnapshot same = snapshot.updatedBy(new ZookeeperTree(testRoot,
                new ZookeeperRawNode(null, false), currentNodes), counting);
        int sameReads = reads[0];
        reads[0] = 0;
        ZookeeperPath added = new ZookeeperPath("/test/added");
        Map<ZookeeperPath, ZookeeperRawNode> grownNodes = new LinkedHashMap<>(currentNodes);
        grownNodes.put(added, raw("added"));
        ZookeeperSnapshot grown = snapshot.updatedBy(new ZookeeperTree(testRoot,
                new ZookeeperRawNode(null, false), grownNodes), counting);
        int grownReads = reads[0];
        reads[0] = 0;
        ZookeeperSnapshot shrunk = snapshot.updatedBy(new ZookeeperTree(testRoot,
                new ZookeeperRawNode(null, false), Map.of(changed, raw("old"))), counting);
        int shrunkReads = reads[0];
        reads[0] = 0;
        ZookeeperPath replacement = new ZookeeperPath("/test/replacement");
        Map<ZookeeperPath, ZookeeperRawNode> replacedNodes = new LinkedHashMap<>();
        replacedNodes.put(changed, raw("old"));
        replacedNodes.put(replacement, raw("replacement"));
        ZookeeperSnapshot replaced = snapshot.updatedBy(new ZookeeperTree(testRoot,
                new ZookeeperRawNode(null, false), replacedNodes), counting);
        int replacedReads = reads[0];
        ZookeeperSnapshot rooted = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), currentNodes), counting);
        reads[0] = 0;
        ZookeeperSnapshot rootedSame = rooted.updatedBy(new ZookeeperTree(testRoot,
                raw("root"), currentNodes), counting);
        int rootedSameReads = reads[0];
        reads[0] = 0;
        ZookeeperSnapshot rootedChanged = rooted.updatedBy(new ZookeeperTree(testRoot,
                raw("new-root"), currentNodes), counting);
        int rootedChangedReads = reads[0];
        reads[0] = 0;
        ZookeeperSnapshot rootedGrown = rooted.updatedBy(new ZookeeperTree(testRoot,
                raw("new-root"), grownNodes), counting);
        int rootedGrownReads = reads[0];
        ZookeeperSnapshot promoted = new ZookeeperSnapshot(partialTree(testRoot,
                new ZookeeperRawNode(null, false), currentNodes, paths), counting);
        reads[0] = 0;
        ZookeeperSnapshot promotedComplete = promoted.updatedBy(new ZookeeperTree(testRoot,
                new ZookeeperRawNode(null, false), currentNodes), counting);
        int promotedReads = reads[0];
        reads[0] = 0;
        ZookeeperSnapshot otherRoot = snapshot.updatedBy(new ZookeeperTree(
                new ZookeeperRoot(new ZookeeperPath("/other")),
                new ZookeeperRawNode(null, false), Map.of(changed, raw("new"))), counting);
        int otherReads = reads[0];
        return "reads=" + partialReads + ",full=" + fullReads
                + ",sameFull=" + (same == snapshot) + "," + sameReads
                + ",grown=" + grown.size() + "," + grownReads
                + ",shrunk=" + shrunk.size() + "," + shrunkReads
                + ",replaced=" + replaced.size() + "," + replacedReads
                + ",rootedSame=" + (rootedSame == rooted) + "," + rootedSameReads
                + ",rootedChanged=" + rootedChanged.getRootNode().getData()
                + "," + rootedChangedReads
                + ",rootedGrown=" + rootedGrown.size() + "," + rootedGrownReads
                + ",promoted=" + promotedComplete.isComplete() + "," + promotedReads
                + ",other=" + otherRoot.size() + "," + otherReads;
    }

    /**
     * Checks the null guards of the new model values.
     *
     * @return number of rejected values
     */
    public String snapshotGuards() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperTree absent = new ZookeeperTree(testRoot);
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(absent, codec);
        ZookeeperPathSet changes = new ZookeeperPathSet(
                Set.of(new ZookeeperPath("/test/guard")));
        ZookeeperSnapshot partial = new ZookeeperSnapshot(partialTree(testRoot,
                new ZookeeperRawNode(null, false), Map.of(), changes), codec);
        ZookeeperPlan plan = new ZookeeperPlan(List.of());
        ZookeeperBaseline guardBaseline = new ZookeeperBaseline();
        ZookeeperDeclaration declaration = new ZookeeperDeclaration(Map.of(),
                new ZookeeperScope(testRoot, policy));
        ZookeeperTreeSource treeSource = (coverage, mode) -> {
            throw new IllegalStateException("not used");
        };
        ZookeeperChangeSource changeSource = new ZookeeperChangeSource() {
            @Override
            public void start() {
            }

            @Override
            public ZookeeperChange check() {
                return new ZookeeperChange.Unchanged();
            }

            @Override
            public boolean isActive() {
                return false;
            }

            @Override
            public void credit(ZookeeperPlan credited) {
            }
        };
        int rejected = rejected(() -> new ZookeeperSnapshot(null, codec))
                + rejected(() -> new ZookeeperSnapshot(absent, null))
                + rejected(() -> new ZookeeperTree(null, new ZookeeperRawNode(null, false),
                        new ZookeeperNodeMap<>(), new ZookeeperCoverage.Complete()))
                + rejected(() -> new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false),
                        null, new ZookeeperCoverage.Complete()))
                + rejected(() -> new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false),
                        new ZookeeperNodeMap<>(), null))
                + rejected(() -> snapshot.updatedBy(null, codec))
                + rejected(() -> snapshot.updatedBy(absent, null))
                + rejected(() -> snapshot.removeSubtrees(null))
                + rejected(() -> new ZookeeperSnapshot.Entry(null, new ZookeeperNode()))
                + rejected(() -> new ZookeeperSnapshot.Entry(
                        new ZookeeperRawNode(null, false), null))
                + rejected(() -> snapshot.applied(null, codec))
                + rejected(() -> snapshot.applied(plan, null))
                + rejected(() -> planner.reconcile(snapshot, null, codec))
                + rejected(() -> new ZookeeperApplyRequest(null, null, null))
                + rejected(() -> new ZookeeperApplyRequest(null, declaration,
                        ZookeeperApplyMode.FULL))
                + rejected(() -> new ZookeeperApplyRequest(declaration, null,
                        ZookeeperApplyMode.ADDITIVE))
                + rejected(() -> new ZookeeperApplyRequest(declaration, declaration, null))
                + rejected(() -> new ZookeeperCoverage.Partial(new ZookeeperPathSet(List.of())))
                + rejected(() -> new ZookeeperCoverage.Partial(null))
                + rejected(() -> new ZookeeperCoverage.Complete().mergedWith(null))
                + rejected(() -> new ZookeeperCoverage.Partial(changes).mergedWith(null))
                + rejected(() -> new ZookeeperRefresh.Remove(new ZookeeperPathSet(List.of())))
                + rejected(() -> new ZookeeperRefresh.Remove(null))
                + rejected(() -> new ZookeeperRefresh.Read(null, ZookeeperReadMode.SYNCED))
                + rejected(() -> new ZookeeperRefresh.Read(
                        new ZookeeperCoverage.Complete(), null))
                + rejected(() -> guardBaseline.replace(null))
                + rejected(() -> guardBaseline.replace(partial))
                + rejected(() -> guardBaseline.use(null))
                + rejected(() -> new ZookeeperStateCache(null, null, null))
                + rejected(() -> new ZookeeperStateCache(null, codec, changeSource))
                + rejected(() -> new ZookeeperStateCache(treeSource, null, changeSource))
                + rejected(() -> new ZookeeperStateCache(treeSource, codec, null))
                + rejected(() -> new ZookeeperTreeLevel(null))
                + rejected(() -> new ZookeeperTreeLevel.Entry(null, new ZookeeperPathSet(Set.of())))
                + rejected(() -> new ZookeeperTreeLevel.Entry(raw("entry"), null))
                + rejected(() -> new ZookeeperChange.Changed(new ZookeeperPathSet(Set.of())))
                + rejected(() -> new ZookeeperChange.Deleted(new ZookeeperPathSet(Set.of())))
                + rejected(() -> new ZookeeperChange.Changed(null))
                + rejected(() -> new ZookeeperChange.Deleted(null));
        int baselineState = guardBaseline.current() == null ? 0 : 1;
        return "rejected=" + (rejected + baselineState);
    }

    /**
     * Merges two chunks of one tree level.
     *
     * @return merged node and children counts
     */
    public String treeLevelMerge() {
        ZookeeperPath parent = new ZookeeperPath("/test/parent");
        ZookeeperPath child = new ZookeeperPath("/test/child");
        ZookeeperTreeLevel first = new ZookeeperTreeLevel(Map.of(parent,
                new ZookeeperTreeLevel.Entry(raw("parent"), new ZookeeperPathSet(List.of(child)))));
        ZookeeperTreeLevel second = new ZookeeperTreeLevel(Map.of(child,
                new ZookeeperTreeLevel.Entry(raw("child"), new ZookeeperPathSet(List.of()))));
        ZookeeperTreeLevel merged = first.merge(second);
        return "entries=" + merged.entries().size()
                + ",children=" + merged.get(parent).children().size();
    }

    /**
     * Checks path set ordering, deduplication and the two traversal orders.
     *
     * @return set size, textual order, depth order, reverse depth order and equality
     */
    public String pathSetOrder() {
        ZookeeperPath a = new ZookeeperPath("/test/a");
        ZookeeperPath child = new ZookeeperPath("/test/a/c");
        ZookeeperPath b = new ZookeeperPath("/test/b");
        ZookeeperPathSet paths = new ZookeeperPathSet(List.of(b, child, a, a));
        ZookeeperPathSet same = new ZookeeperPathSet(List.of(a, child, b));
        return "size=" + paths.size() + ",empty=" + paths.isEmpty()
                + ",list=" + paths.asList() + ",depth=" + paths.byDepth()
                + ",reverse=" + paths.byDepthReversed()
                + ",equal=" + paths.equals(same)
                + ",hash=" + (paths.hashCode() == same.hashCode())
                + ",text=" + paths;
    }

    /**
     * Checks the path set update operations and their guards.
     *
     * @return update sizes, identity results, immutability and the rejected inputs
     */
    public String pathSetEdges() {
        ZookeeperPath a = new ZookeeperPath("/test/a");
        ZookeeperPath child = new ZookeeperPath("/test/a/child");
        ZookeeperPath b = new ZookeeperPath("/test/b");
        ZookeeperPath c = new ZookeeperPath("/test/c");
        ZookeeperPathSet base = new ZookeeperPathSet(List.of(a));
        ZookeeperPathSet added = base.with(b).plus(List.of(c));
        ZookeeperPathSet topmost = new ZookeeperPathSet(List.of(a, child, b)).topmost();
        ZookeeperPathSet rootSet = new ZookeeperPathSet(List.of(new ZookeeperPath("/"), a));
        ZookeeperPathSet emptySet = new ZookeeperPathSet(List.of());
        boolean sameWith = base.with(a) == base;
        boolean sameWithout = base.without(b) == base;
        boolean samePlus = base.plus(List.of()) == base;
        boolean sameMinus = added.minus(List.of()) == added;
        boolean samePlusPresent = added.plus(List.of(a)) == added;
        boolean sameMinusAbsent = added.minus(List.of(new ZookeeperPath("/test/none"))) == added;
        ZookeeperPathSet multiAdded = added.plus(List.of(new ZookeeperPath("/test/d"), a));
        ZookeeperPathSet multiMinus = added.minus(List.of(a, b));
        boolean immutable;
        try {
            base.add(a);
            immutable = false;
        } catch (UnsupportedOperationException e) {
            immutable = true;
        }
        int rejected = rejected(() -> new ZookeeperPathSet(null))
                + rejected(() -> new ZookeeperPathSet(Arrays.asList(a, null)))
                + rejected(() -> base.with(null))
                + rejected(() -> base.without(null))
                + rejected(() -> base.plus(null))
                + rejected(() -> base.plus(Arrays.asList(a, null)))
                + rejected(() -> base.minus(null))
                + rejected(() -> base.minus(Arrays.asList(a, null)))
                + rejected(() -> base.containsAncestorOf(null));
        return "added=" + added.size() + ",removed=" + added.without(a).size()
                + ",minus=" + added.minus(List.of(b)).size()
                + ",sameWith=" + sameWith + ",sameWithout=" + sameWithout
                + ",samePlus=" + samePlus + ",sameMinus=" + sameMinus
                + ",samePlusPresent=" + samePlusPresent
                + ",sameMinusAbsent=" + sameMinusAbsent
                + ",multiAdded=" + multiAdded.size()
                + ",multiMinus=" + multiMinus.size()
                + ",topmost=" + topmost.size() + "," + topmost.contains(child)
                + "," + topmost.containsAncestorOf(child) + "," + topmost.containsAncestorOf(a)
                + ",rootAncestor=" + rootSet.containsAncestorOf(child)
                + "," + rootSet.containsAncestorOf(new ZookeeperPath("/"))
                + ",emptyAncestor=" + emptySet.containsAncestorOf(child)
                + ",contains=" + added.contains(a) + "," + added.contains("x")
                + ",immutable=" + immutable + ",rejected=" + rejected;
    }

    /**
     * Checks node map merging, subtree removal, immutability and the null guards.
     *
     * @return map sizes, path count, lookups, identity results and rejected inputs
     */
    public String nodeMapEdges() {
        ZookeeperPath a = new ZookeeperPath("/test/a");
        ZookeeperPath child = new ZookeeperPath("/test/a/child");
        ZookeeperPath aa = new ZookeeperPath("/test/aa");
        ZookeeperPath b = new ZookeeperPath("/test/b");
        Map<ZookeeperPath, ZookeeperRawNode> nodes = new LinkedHashMap<>();
        nodes.put(a, raw("a"));
        nodes.put(child, raw("child"));
        nodes.put(aa, raw("aa"));
        ZookeeperNodeMap<ZookeeperRawNode> map = new ZookeeperNodeMap<>(nodes);
        ZookeeperNodeMap<ZookeeperRawNode> merged = map.with(b, raw("b"))
                .withAll(Map.of(aa, raw("aa2")))
                .merge(new ZookeeperNodeMap<>(Map.of(b, raw("b2"))));
        ZookeeperPath none = new ZookeeperPath("/test/none");
        ZookeeperNodeMap<ZookeeperRawNode> without = merged.without(a);
        ZookeeperNodeMap<ZookeeperRawNode> removed = merged.removeSubtrees(
                new ZookeeperPathSet(List.of(a)));
        ZookeeperNodeMap<ZookeeperRawNode> multiRemoved = merged.removeSubtrees(List.of(a, b));
        ZookeeperNodeMap<ZookeeperRawNode> singleRemoved = merged.removeSubtree(a);
        boolean sameRemoveAbsent = merged.removeSubtree(none) == merged;
        boolean sameRemoveSibling = merged.removeSubtree(new ZookeeperPath("/test/ab")) == merged;
        boolean sameRemoveSubtreesAbsent = merged.removeSubtrees(List.of(none)) == merged;
        boolean sparseRemoved = new ZookeeperNodeMap<>(Map.of(child, raw("child")))
                .removeSubtree(a).isEmpty();
        Map<ZookeeperPath, ZookeeperRawNode> nullKey = new LinkedHashMap<>();
        nullKey.put(null, raw("x"));
        Map<ZookeeperPath, ZookeeperRawNode> nullValue = new LinkedHashMap<>();
        nullValue.put(a, null);
        int rejected = rejected(() -> new ZookeeperNodeMap<ZookeeperRawNode>(null))
                + rejected(() -> new ZookeeperNodeMap<>(nullKey))
                + rejected(() -> new ZookeeperNodeMap<>(nullValue))
                + rejected(() -> map.with(null, raw("x")))
                + rejected(() -> map.with(a, null))
                + rejected(() -> map.withAll(null))
                + rejected(() -> map.withAll(nullKey))
                + rejected(() -> map.withAll(nullValue))
                + rejected(() -> map.without(null))
                + rejected(() -> map.merge(null))
                + rejected(() -> map.removeSubtree(null))
                + rejected(() -> map.removeSubtrees(null))
                + rejected(() -> map.removeSubtrees(Arrays.asList(a, null)));
        boolean immutable;
        try {
            map.put(a, raw("x"));
            immutable = false;
        } catch (UnsupportedOperationException e) {
            immutable = true;
        }
        return "size=" + map.size() + ",empty=" + map.isEmpty()
                + ",merged=" + merged.size() + ",without=" + without.size()
                + ",removed=" + removed.size()
                + ",multiRemoved=" + multiRemoved.size()
                + ",singleRemoved=" + singleRemoved.size()
                + ",sameRemoveAbsent=" + sameRemoveAbsent
                + ",sameRemoveSibling=" + sameRemoveSibling
                + ",sameRemoveSubtreesAbsent=" + sameRemoveSubtreesAbsent
                + ",sparseRemoved=" + sparseRemoved
                + ",paths=" + map.paths().size() + ",keys=" + map.keySet().size()
                + ",entries=" + map.entrySet().size()
                + ",get=" + (map.get(a) != null) + "," + (map.get("x") == null)
                + ",contains=" + map.containsKey(a) + "," + map.containsKey("x")
                + ",same=" + (map.withAll(Map.of()) == map)
                + "," + (map.without(b) == map)
                + "," + (map.removeSubtrees(List.of()) == map)
                + ",immutable=" + immutable + ",rejected=" + rejected
                + ",emptyMap=" + new ZookeeperNodeMap<ZookeeperRawNode>().isEmpty();
    }

    /**
     * Checks the event ledger accounting: changed, deleted, credited and shortfall paths.
     *
     * @return states and path counts of the ledger scenarios plus the rejected inputs
     */
    public String eventLedger() {
        ZookeeperPath deleted = new ZookeeperPath("/test/ledger-deleted");
        ZookeeperPath changed = new ZookeeperPath("/test/ledger-changed");
        ZookeeperPath credited = new ZookeeperPath("/test/ledger-credited");
        ZookeeperPath shortfall = new ZookeeperPath("/test/ledger-shortfall");
        ZookeeperEventLedger deletes = new ZookeeperEventLedger();
        deletes.record(deleted, ZookeeperEventKind.DELETED);
        ZookeeperChange deletedChange = deletes.take();
        ZookeeperEventLedger changedLedger = new ZookeeperEventLedger();
        changedLedger.record(changed, ZookeeperEventKind.CREATED);
        changedLedger.record(changed, ZookeeperEventKind.CHILDREN_CHANGED);
        ZookeeperChange changedChange = changedLedger.take();
        ZookeeperEventLedger creditedLedger = new ZookeeperEventLedger();
        creditedLedger.credit(List.of(credited));
        creditedLedger.record(credited, ZookeeperEventKind.DATA_CHANGED);
        ZookeeperChange creditedChange = creditedLedger.take();
        ZookeeperEventLedger ownLedger = new ZookeeperEventLedger();
        ownLedger.credit(List.of(credited));
        ZookeeperChange ownChange = ownLedger.take();
        ZookeeperChange ownAgain = ownLedger.take();
        ZookeeperEventLedger shortLedger = new ZookeeperEventLedger();
        shortLedger.credit(List.of(shortfall, shortfall));
        shortLedger.record(shortfall, ZookeeperEventKind.DELETED);
        ZookeeperChange shortChange = shortLedger.take();
        boolean idle = deletes.takeActivity();
        changedLedger.record(changed, ZookeeperEventKind.DATA_CHANGED);
        boolean active = changedLedger.takeActivity();
        ZookeeperMutation mutation = new ZookeeperMutation.Create(changed, null, false, false);
        int rejected = rejected(() -> deletes.record(null, ZookeeperEventKind.CREATED))
                + rejected(() -> deletes.record(changed, null))
                + rejected(() -> deletes.record(changed, ZookeeperEventKind.NONE))
                + rejected(() -> deletes.credit(null))
                + rejected(() -> deletes.credit(Arrays.asList(changed, null)))
                + rejected(() -> deletes.creditMutations(null))
                + rejected(() -> deletes.creditMutations(Arrays.asList(mutation, null)));
        changedLedger.reset();
        ZookeeperChange reset = changedLedger.take();
        ZookeeperChange lost = new ZookeeperChange.Lost();
        ZookeeperChange unavailable = new ZookeeperChange.Unavailable();
        ZookeeperChange unchanged = new ZookeeperChange.Unchanged();
        return "deleted=" + deletedChange.getClass().getSimpleName()
                + ",deletedPaths=" + changePaths(deletedChange)
                + ",deletedRefresh=" + describe(deletedChange.refresh())
                + ",changed=" + changedChange.getClass().getSimpleName()
                + ",changedPaths=" + changePaths(changedChange)
                + ",changedRefresh=" + describe(changedChange.refresh())
                + ",credited=" + creditedChange.getClass().getSimpleName()
                + ",own=" + ownChange.getClass().getSimpleName()
                + ",ownPaths=" + changePaths(ownChange)
                + ",ownAgain=" + ownAgain.getClass().getSimpleName()
                + ",shortfall=" + shortChange.getClass().getSimpleName()
                + ",shortfallPaths=" + changePaths(shortChange)
                + ",activity=" + idle + "," + active
                + ",reset=" + reset.getClass().getSimpleName()
                + ",resetRefresh=" + describe(reset.refresh())
                + ",lost=" + describe(lost.refresh()) + "," + lost.isFullReadRequired()
                + ",unavailable=" + describe(unavailable.refresh()) + ","
                + unavailable.isFullReadRequired()
                + ",unchangedFull=" + unchanged.isFullReadRequired()
                + ",emptyPaths=" + unchanged.paths().size() + "," + lost.paths().size()
                + ",rejected=" + rejected;
    }

    /**
     * Checks the managed scope boundary: containment, membership and declaration validation.
     *
     * @return scope flags, the rejected declaration and the rejected null inputs
     */
    public String scopeEdges() {
        ZookeeperRoot root = new ZookeeperRoot(new ZookeeperPath("/test"));
        ZookeeperPathPolicy scopedPolicy = path -> !path.value().endsWith("/ignored");
        ZookeeperScope scope = new ZookeeperScope(root, scopedPolicy);
        ZookeeperScope serverScope = new ZookeeperScope(
                new ZookeeperRoot(new ZookeeperPath("/")), path -> true);
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/ignored", "value");
        String ignoredDeclaration;
        try {
            new ZookeeperDeclaration(declared, scope);
            ignoredDeclaration = "accepted";
        } catch (IllegalStateException e) {
            ignoredDeclaration = e.getClass().getSimpleName();
        }
        String outsideDeclaration;
        try {
            scope.requireManaged(new ZookeeperPath("/other"));
            outsideDeclaration = "accepted";
        } catch (IllegalStateException e) {
            outsideDeclaration = e.getClass().getSimpleName();
        }
        int rejected = rejected(() -> new ZookeeperScope(null, scopedPolicy))
                + rejected(() -> new ZookeeperScope(root, null))
                + rejected(() -> new ZookeeperDeclaration(Map.of(), null));
        return "root=" + scope.rootPath()
                + ",serverRoot=" + scope.isServerRoot() + "," + serverScope.isServerRoot()
                + ",inside=" + scope.contains(new ZookeeperPath("/test/child"))
                + ",self=" + scope.contains(root.path())
                + ",outsideContainer=" + scope.contains(new ZookeeperPath("/other"))
                + ",managed=" + scope.isManaged(new ZookeeperPath("/test/child"))
                + ",ignored=" + scope.isManaged(new ZookeeperPath("/test/ignored"))
                + ",outside=" + scope.isManaged(new ZookeeperPath("/other"))
                + ",nullPath=" + scope.isManaged(null)
                + ",ignoredDeclaration=" + ignoredDeclaration
                + ",outsideDeclaration=" + outsideDeclaration
                + ",rejected=" + rejected;
    }

    private int changePaths(ZookeeperChange change) {
        if (change instanceof ZookeeperChange.Changed changed) {
            return changed.paths().size();
        }
        if (change instanceof ZookeeperChange.Deleted deleted) {
            return deleted.paths().size();
        }
        return 0;
    }

    private String describe(ZookeeperRefresh refresh) {
        if (refresh instanceof ZookeeperRefresh.Read read) {
            String coverage = read.coverage().isComplete()
                    ? "complete" : "partial:" + read.coverage().paths().size();
            return refresh.kind() + "(" + coverage + "," + read.mode() + ")";
        }
        if (refresh instanceof ZookeeperRefresh.Remove remove) {
            return refresh.kind() + "(" + remove.paths().size() + ")";
        }
        return refresh.kind().name();
    }

    /**
     * Checks the operation result values and their null guards.
     *
     * @return applied flags, executed plan sizes and the rejected results
     */
    public String operationResults() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(tree(testRoot, Map.of()), codec);
        ZookeeperPath path = new ZookeeperPath("/test/result");
        ZookeeperMutation.Create create = new ZookeeperMutation.Create(path, null, false, true);
        ZookeeperMutation.Update update = new ZookeeperMutation.Update(path,
                "value".getBytes(StandardCharsets.UTF_8), false);
        ZookeeperMutation.Delete delete = new ZookeeperMutation.Delete(path);
        ZookeeperPlan mixed = new ZookeeperPlan(List.of(delete, create, update));
        ZookeeperPlan deletePlan = new ZookeeperPlan(List.of(delete));
        ZookeeperApplyResult applied = new ZookeeperApplyResult(true, snapshot, mixed);
        ZookeeperApplyResult empty = new ZookeeperApplyResult(
                false, null, new ZookeeperPlan(List.of()));
        ZookeeperApplyResult cleared = new ZookeeperApplyResult(
                true, snapshot, new ZookeeperPlan(List.of()));
        int rejected = rejected(() -> new ZookeeperApplyResult(false, null, null))
                + rejected(() -> new ZookeeperPlan(null));
        return "applied=" + applied.applied() + ",executed=" + applied.executed().mutations().size()
                + ",snapshot=" + (applied.snapshot() != null)
                + ",nullSnapshot=" + (empty.snapshot() == null)
                + ",clear=" + cleared.applied()
                + ",clearEmpty=" + cleared.executed().isEmpty()
                + ",single=" + mixed.isSingle()
                + ",deleteOnly=" + mixed.isDeleteOnly() + "," + deletePlan.isDeleteOnly()
                + "," + cleared.executed().isDeleteOnly()
                + ",deletes=" + mixed.deletes().size()
                + ",creates=" + mixed.creates().size()
                + ",updates=" + mixed.updates().size()
                + ",writes=" + mixed.writes().size()
                + ",rejected=" + rejected;
    }

    /**
     * Checks that the snapshot result is folded from the executed plan.
     *
     * @return node values, mode, completeness and the empty-plan result
     */
    public String snapshotAppliedPlan() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPath changed = new ZookeeperPath("/test/apply-changed");
        ZookeeperPath kept = new ZookeeperPath("/test/apply-kept");
        ZookeeperPath removed = new ZookeeperPath("/test/apply-removed");
        ZookeeperPath created = new ZookeeperPath("/test/apply-created");
        Map<ZookeeperPath, ZookeeperRawNode> nodes = new LinkedHashMap<>();
        nodes.put(changed, raw("old"));
        nodes.put(kept, raw("keep"));
        nodes.put(removed, raw("gone"));
        ZookeeperSnapshot snapshot = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), nodes), codec);
        ZookeeperPlan plan = new ZookeeperPlan(List.of(
                new ZookeeperMutation.Delete(removed),
                new ZookeeperMutation.Update(changed, raw("new").data(), false),
                new ZookeeperMutation.Create(created, raw("created").data(), true, true)));
        ZookeeperSnapshot result = snapshot.applied(plan, codec);
        ZookeeperSnapshot empty = snapshot.applied(new ZookeeperPlan(List.of()), codec);
        boolean sameEmpty = empty == snapshot;
        ZookeeperCoverage coverage = new ZookeeperCoverage.Partial(
                new ZookeeperPathSet(Set.of(changed)));
        boolean partial = new ZookeeperSnapshot(
                new ZookeeperTree(testRoot, raw("root"), Map.of(), coverage), codec)
                .applied(plan, codec).isComplete();
        return "changed=" + data(result, changed)
                + ",created=" + data(result, created)
                + ",ephemeral=" + result.getNode(created).isEphemeral()
                + ",kept=" + data(result, kept)
                + ",removed=" + (result.getNode(removed) == null)
                + ",size=" + result.size()
                + ",root=" + result.getRootNode().getData()
                + ",emptySize=" + empty.size() + ",sameEmpty=" + sameEmpty
                + ",complete=" + result.isComplete() + "," + partial;
    }

    /**
     * Checks the plan application of root create, update and delete.
     *
     * @return root values and the absent result
     */
    public String snapshotAppliedRoot() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperSnapshot absent = new ZookeeperSnapshot(new ZookeeperTree(testRoot), codec);
        ZookeeperSnapshot created = absent.applied(new ZookeeperPlan(List.of(
                new ZookeeperMutation.Create(testRoot.path(), raw("root").data(), false, false))),
                codec);
        ZookeeperSnapshot updated = created.applied(new ZookeeperPlan(List.of(
                new ZookeeperMutation.Update(testRoot.path(), raw("new").data(), false))), codec);
        ZookeeperSnapshot populated = updated.applied(new ZookeeperPlan(List.of(
                new ZookeeperMutation.Create(testRoot.path().child("child"),
                        raw("child").data(), false, true))), codec);
        ZookeeperSnapshot deleted = populated.applied(new ZookeeperPlan(List.of(
                new ZookeeperMutation.Delete(testRoot.path()))), codec);
        return "created=" + created.getRootNode().getData()
                + ",updated=" + updated.getRootNode().getData()
                + ",deleted=" + deleted.isAbsent() + ",size=" + deleted.size();
    }

    /**
     * Checks coverage completeness, path ownership and merging.
     *
     * @return coverage flags, path counts and the merged coverage
     */
    public String coverageEdges() {
        ZookeeperPath a = new ZookeeperPath("/test/a");
        ZookeeperPath b = new ZookeeperPath("/test/b");
        ZookeeperCoverage first = new ZookeeperCoverage.Partial(
                new ZookeeperPathSet(List.of(a)));
        ZookeeperCoverage second = new ZookeeperCoverage.Partial(
                new ZookeeperPathSet(List.of(b)));
        ZookeeperCoverage complete = new ZookeeperCoverage.Complete();
        ZookeeperCoverage union = first.mergedWith(second);
        ZookeeperCoverage withComplete = first.mergedWith(complete);
        ZookeeperCoverage sameUnion = first.mergedWith(first);
        return "partial=" + first.isComplete() + ",paths=" + first.paths().size()
                + ",complete=" + complete.isComplete() + ",completePaths="
                + complete.paths().size()
                + ",union=" + union.isComplete() + ",unionPaths=" + union.paths().size()
                + ",withComplete=" + withComplete.isComplete()
                + ",sameUnion=" + (sameUnion == first)
                + ",text=" + first + "," + complete;
    }

    /**
     * Checks the refresh kinds, their text and the read mode of every action.
     *
     * @return refresh kinds and their textual form
     */
    public String refreshEdges() {
        ZookeeperPathSet paths = new ZookeeperPathSet(
                List.of(new ZookeeperPath("/test/refresh")));
        ZookeeperRefresh none = new ZookeeperRefresh.None();
        ZookeeperRefresh remove = new ZookeeperRefresh.Remove(paths);
        ZookeeperRefresh read = new ZookeeperRefresh.Read(
                new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED);
        return "none=" + none.kind() + "," + none
                + ",remove=" + remove.kind() + "," + remove
                + ",read=" + read.kind() + "," + read;
    }

    /**
     * Checks the apply request views, the derived read coverage and the empty additive guard.
     *
     * @return request flags, node and path counts and the rejected empty coverage
     */
    public String applyRequestEdges() {
        ZookeeperRoot root = testRoot();
        ZookeeperScope scope = new ZookeeperScope(root, policy);
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/full", "full");
        Map<Object, Object> changed = new LinkedHashMap<>();
        changed.put("/test/changed", "changed");
        ZookeeperDeclaration full = new ZookeeperDeclaration(declared, scope);
        ZookeeperDeclaration delta = new ZookeeperDeclaration(changed, scope);
        ZookeeperApplyRequest fullRequest = new ZookeeperApplyRequest(full, full,
                ZookeeperApplyMode.FULL);
        ZookeeperApplyRequest additive = new ZookeeperApplyRequest(full, delta,
                ZookeeperApplyMode.ADDITIVE);
        ZookeeperApplyRequest empty = new ZookeeperApplyRequest(full,
                new ZookeeperDeclaration(Map.of(), scope), ZookeeperApplyMode.ADDITIVE);
        String emptyCoverage;
        try {
            empty.readCoverage();
            emptyCoverage = "accepted";
        } catch (IllegalStateException e) {
            emptyCoverage = e.getClass().getSimpleName();
        }
        return "authoritative=" + fullRequest.isAuthoritative()
                + ",additive=" + additive.isAuthoritative()
                + ",fullNodes=" + fullRequest.nodesToApply().getNodes().size()
                + ",additiveNodes=" + additive.nodesToApply().getNodes().size()
                + ",fullPaths=" + fullRequest.pathsToApply().size()
                + ",additivePaths=" + additive.pathsToApply().size()
                + ",readFull=" + fullRequest.readCoverage().isComplete()
                + ",readPartial=" + additive.readCoverage().isComplete()
                + ",partialPaths=" + additive.readCoverage().paths().size()
                + ",empty=" + emptyCoverage;
    }

    /**
     * Checks the baseline preparation, rejection and pending change policy.
     *
     * @return the baseline flags
     */
    public String baselineEdges() {
        ZookeeperRoot root = testRoot();
        ZookeeperPath path = new ZookeeperPath("/test/baseline");
        ZookeeperSnapshot complete = new ZookeeperSnapshot(
                tree(root, Map.of(path, raw("value"))), codec);
        ZookeeperSnapshot partial = new ZookeeperSnapshot(
                partialTree(root, new ZookeeperRawNode(null, false), Map.of(),
                        new ZookeeperPathSet(List.of(path))), codec);
        ZookeeperBaseline baseline = new ZookeeperBaseline();
        baseline.beginTest();
        boolean insideAccepted = baseline.accept(complete);
        boolean insidePrepared = baseline.takePrepared() != null;
        baseline.endTest();
        boolean outsideAccepted = baseline.accept(complete);
        boolean prepared = baseline.takePrepared() != null;
        boolean rejected = baseline.accept(partial);
        boolean rejectedCurrent = baseline.current() == null;
        baseline.replace(complete);
        baseline.use(new ZookeeperChange.Changed(new ZookeeperPathSet(List.of(path))));
        boolean pending = baseline.takePending() != null;
        baseline.accept(complete);
        baseline.discardPrepared();
        boolean discarded = baseline.takePrepared() == null;
        boolean nullAccepted = baseline.accept(null);
        baseline.invalidate();
        return "inside=" + insideAccepted + "," + insidePrepared
                + ",outside=" + outsideAccepted + ",prepared=" + prepared
                + ",rejected=" + rejected + "," + rejectedCurrent
                + ",pending=" + pending + ",discarded=" + discarded
                + ",nullAccepted=" + nullAccepted
                + ",invalidated=" + (baseline.current() == null);
    }

    /**
     * Checks the typed apply mode and its mapping from the storage flag.
     *
     * @return the removal decision of both modes
     */
    public String applyModeEdges() {
        return "full=" + ZookeeperApplyMode.FULL.removesUnexpected()
                + ",additive=" + ZookeeperApplyMode.ADDITIVE.removesUnexpected()
                + ",ofFull=" + ZookeeperApplyMode.of(true)
                + ",ofAdditive=" + ZookeeperApplyMode.of(false);
    }

    /**
     * Checks the breadth-first tree assembly, child filtering and the vanished-node signal.
     *
     * @return level contents, tree sizes and the failure outcomes
     */
    public String treeAssembly() {
        ZookeeperRoot testRoot = testRoot();
        ZookeeperPathPolicy filtered = path -> !path.value().endsWith("/ignored");
        ZookeeperScope scope = new ZookeeperScope(testRoot, filtered);
        ZookeeperPath a = new ZookeeperPath("/test/a");
        ZookeeperPath b = new ZookeeperPath("/test/a/b");
        ZookeeperTreeAssembly assembly = new ZookeeperTreeAssembly(scope);
        String first = assembly.currentLevel().toString();
        assembly.accept(new ZookeeperTreeLevel(Map.of(testRoot.path(),
                new ZookeeperTreeLevel.Entry(raw("root"), new ZookeeperPathSet(
                        List.of(testRoot.path().child("a"), testRoot.path().child("ignored")))))));
        String second = assembly.currentLevel().toString();
        assembly.accept(new ZookeeperTreeLevel(Map.of(a,
                new ZookeeperTreeLevel.Entry(raw("a"),
                        new ZookeeperPathSet(List.of(a.child("b")))))));
        String third = assembly.currentLevel().toString();
        assembly.accept(new ZookeeperTreeLevel(Map.of(b,
                new ZookeeperTreeLevel.Entry(raw("b"), new ZookeeperPathSet(List.of())))));
        ZookeeperTree tree = assembly.tree();

        ZookeeperPath z = new ZookeeperPath("/test/z");
        ZookeeperPath y = new ZookeeperPath("/test/a/y");
        ZookeeperPath x = new ZookeeperPath("/test/z/x");
        ZookeeperTreeAssembly wide = new ZookeeperTreeAssembly(scope);
        wide.accept(new ZookeeperTreeLevel(Map.of(testRoot.path(),
                new ZookeeperTreeLevel.Entry(raw("root"),
                        new ZookeeperPathSet(List.of(z, a))))));
        wide.accept(new ZookeeperTreeLevel(Map.of(
                a, new ZookeeperTreeLevel.Entry(raw("a"),
                        new ZookeeperPathSet(List.of(y, b))),
                z, new ZookeeperTreeLevel.Entry(raw("z"),
                        new ZookeeperPathSet(List.of(x))))));
        String wideLevel = wide.currentLevel().toString();

        ZookeeperTreeAssembly absentAssembly = new ZookeeperTreeAssembly(scope);
        absentAssembly.accept(new ZookeeperTreeLevel(Map.of()));
        ZookeeperTree absent = absentAssembly.tree();

        ZookeeperTreeAssembly vanished = new ZookeeperTreeAssembly(scope);
        vanished.accept(new ZookeeperTreeLevel(Map.of(testRoot.path(),
                new ZookeeperTreeLevel.Entry(raw("root"),
                        new ZookeeperPathSet(List.of(testRoot.path().child("a")))))));
        String vanishedPath;
        try {
            vanished.accept(new ZookeeperTreeLevel(Map.of()));
            vanishedPath = "accepted";
        } catch (ZookeeperNodeVanishedException e) {
            vanishedPath = e.getPath().value();
        }

        ZookeeperTreeAssembly early = new ZookeeperTreeAssembly(scope);
        String earlyTree = failure(early::tree);
        early.accept(new ZookeeperTreeLevel(Map.of(testRoot.path(),
                new ZookeeperTreeLevel.Entry(raw("root"), new ZookeeperPathSet(List.of())))));
        String extra = failure(() -> early.accept(new ZookeeperTreeLevel(Map.of())));
        int rejected = rejected(() -> new ZookeeperTreeAssembly(null))
                + rejected(() -> new ZookeeperScope(null, filtered))
                + rejected(() -> new ZookeeperScope(testRoot, null))
                + rejected(() -> early.accept(null));
        return "level0=" + first + ",level1=" + second + ",level2=" + third
                + ",wide=" + wideLevel
                + ",size=" + tree.size() + ",assembled=" + assembly.size()
                + ",nodes=" + assembly.nodes().size()
                + ",root=" + tree.hasRoot() + "," + absent.hasRoot() + ",absent=" + absent.size()
                + ",vanished=" + vanishedPath
                + ",early=" + earlyTree + ",extra=" + extra
                + ",rejected=" + rejected;
    }

    private String failure(Runnable action) {
        try {
            action.run();
            return "ok";
        } catch (IllegalStateException e) {
            return e.getClass().getSimpleName();
        }
    }

    private ZookeeperRoot testRoot() {
        return new ZookeeperRoot(new ZookeeperPath("/test"));
    }

    private ZookeeperTree tree(ZookeeperRoot root, Map<ZookeeperPath, ZookeeperRawNode> nodes) {
        return new ZookeeperTree(root, new ZookeeperRawNode(null, false), nodes);
    }

    private ZookeeperTree partialTree(ZookeeperRoot root,
                                      Map<ZookeeperPath, ZookeeperRawNode> nodes,
                                      ZookeeperPathSet paths) {
        return partialTree(root, new ZookeeperRawNode(null, false), nodes, paths);
    }

    private ZookeeperTree partialTree(ZookeeperRoot root, ZookeeperRawNode rootRaw,
                                      Map<ZookeeperPath, ZookeeperRawNode> nodes,
                                      ZookeeperPathSet paths) {
        return new ZookeeperTree(root, rootRaw, nodes, new ZookeeperCoverage.Partial(paths));
    }

    private ZookeeperRawNode raw(String value) {
        return new ZookeeperRawNode(value.getBytes(StandardCharsets.UTF_8), false);
    }

    private Object data(ZookeeperSnapshot snapshot, ZookeeperPath path) {
        ZookeeperNode node = snapshot.getNode(path);
        return node == null ? null : node.getData();
    }

    private int rejected(Runnable action) {
        try {
            action.run();
            return 0;
        } catch (IllegalArgumentException e) {
            return 1;
        }
    }

    private boolean valid(String path) {
        try {
            new ZookeeperPath(path);
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
