package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChange;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChangeSource;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperCoverage;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReadMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperStateCache;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTree;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeSource;
import lombok.RequiredArgsConstructor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test probe of the snapshot cache decisions that depend on a partially known tree.
 * <p>
 * The probe scripts the tree source and the change source, so an incomplete apply result and a
 * changed snapshot refresh are checked without producing those races on a live server.
 */
@RequiredArgsConstructor
public class ZookeeperCacheProbe {

    private final ZookeeperRoot root;
    private final ZookeeperNodeSerde codec;

    /**
     * Checks that an incomplete applied tree is not accepted as the baseline.
     *
     * @return snapshot size after the forced read
     */
    public String incompleteTreeInvalidates() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-incomplete");
        ZookeeperTreeSource source = source();
        ZookeeperTree complete = tree(Map.of(path, raw("value")));
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED))
                .thenReturn(complete);
        ZookeeperStateCache cache = cache(source, changeSource());
        ZookeeperTree partial = new ZookeeperTree(root, new ZookeeperRawNode(null, false),
                Map.of(), new ZookeeperCoverage.Partial(new ZookeeperPathSet(Set.of(path))));
        cache.acceptSnapshot(new ZookeeperSnapshot(partial, codec));
        Map<String, Object> snapshot = cache.getCurrentSnapshot();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED);
        return "size=" + snapshot.size();
    }

    /**
     * Checks that a delete-only result without a cached tree performs a full drained read.
     *
     * @return snapshot size after the full read
     */
    public String deleteOnlyWithoutTree() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-delete");
        ZookeeperTreeSource source = source();
        ZookeeperTree complete = tree(Map.of(path, raw("value")));
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED))
                .thenReturn(complete);
        ZookeeperStateCache cache = cache(source, changeSource());
        cache.useChange(change(Set.of(path), true));
        Map<String, Object> snapshot = cache.getCurrentSnapshot();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED);
        return "size=" + snapshot.size();
    }

    /**
     * Checks that a delete-only refresh stops at plain and slash-prefixed siblings.
     *
     * @return snapshot sizes of both sibling shapes
     */
    public String deleteOnlyWithSibling() throws Exception {
        ZookeeperPath deleted = new ZookeeperPath("/test/cache-a");
        ZookeeperPath child = new ZookeeperPath("/test/cache-a/child");
        ZookeeperPath plain = new ZookeeperPath("/test/cache-aa");
        Map<ZookeeperPath, ZookeeperRawNode> plainNodes = new LinkedHashMap<>();
        plainNodes.put(deleted, raw("deleted"));
        plainNodes.put(child, raw("child"));
        plainNodes.put(plain, raw("plain"));
        int plainSize = refreshDeleteOnly(tree(plainNodes), deleted).size();

        ZookeeperPath slash = new ZookeeperPath("/test/cache-b/child");
        Map<ZookeeperPath, ZookeeperRawNode> slashNodes = new LinkedHashMap<>();
        slashNodes.put(deleted, raw("deleted"));
        slashNodes.put(child, raw("child"));
        slashNodes.put(slash, raw("slash"));
        int slashSize = refreshDeleteOnly(tree(slashNodes), deleted).size();

        return "plain=" + plainSize + ",slash=" + slashSize;
    }

    /**
     * Checks that a changed result without delete-only mode merges the partial tree.
     *
     * @return snapshot size after the partial merge
     */
    public String changedWithoutDeleteOnly() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-changed");
        ZookeeperTree current = tree(Map.of(path, raw("old")));
        ZookeeperTree partial = tree(Map.of(path, raw("new")),
                new ZookeeperCoverage.Partial(new ZookeeperPathSet(Set.of(path))));
        ZookeeperTreeSource source = source();
        Mockito.when(source.read(ArgumentMatchers.any(ZookeeperCoverage.Partial.class),
                ArgumentMatchers.eq(ZookeeperReadMode.DRAINED))).thenReturn(partial);
        ZookeeperStateCache cache = cache(source, changeSource());
        cache.beginTest();
        cache.acceptSnapshot(new ZookeeperSnapshot(current, codec));
        cache.useChange(change(Set.of(path), false));
        Map<String, Object> result = cache.getCurrentSnapshot();
        cache.endTest();
        return "size=" + result.size();
    }

    /**
     * Checks that a partial merge with a missing parent falls back to a full drained read.
     *
     * @return snapshot size after the fallback read
     */
    public String changedMergeFallsBack() throws Exception {
        ZookeeperPath child = new ZookeeperPath("/test/cache-fallback/child");
        ZookeeperTree current = tree(Map.of());
        ZookeeperTree partial = tree(Map.of(child, raw("value")),
                new ZookeeperCoverage.Partial(new ZookeeperPathSet(Set.of(child))));
        ZookeeperTree full = tree(Map.of());
        ZookeeperTreeSource source = source();
        Mockito.when(source.read(ArgumentMatchers.any(ZookeeperCoverage.Partial.class),
                ArgumentMatchers.eq(ZookeeperReadMode.DRAINED))).thenReturn(partial);
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED))
                .thenReturn(full);
        ZookeeperStateCache cache = cache(source, changeSource());
        cache.beginTest();
        cache.acceptSnapshot(new ZookeeperSnapshot(current, codec));
        cache.useChange(change(Set.of(child), false));
        Map<String, Object> result = cache.getCurrentSnapshot();
        cache.endTest();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED);
        return "size=" + result.size();
    }

    /**
     * Checks that a changed result without a cached tree performs a full drained read.
     *
     * @return snapshot size after the full read
     */
    public String changedWithoutTreeReadsFull() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-changed-missing");
        ZookeeperTree complete = tree(Map.of(path, raw("value")));
        ZookeeperTreeSource source = source();
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED))
                .thenReturn(complete);
        ZookeeperStateCache cache = cache(source, changeSource());
        cache.useChange(change(Set.of(path), false));
        Map<String, Object> result = cache.getCurrentSnapshot();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED);
        return "size=" + result.size();
    }

    /**
     * Checks that a snapshot prepared outside a test is consumed without a read.
     *
     * @return snapshot size and whether the sources were touched
     */
    public String preparedBaselineIsConsumed() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-prepared");
        ZookeeperTreeSource source = source();
        ZookeeperChangeSource changes = changeSource();
        ZookeeperStateCache cache = cache(source, changes);
        cache.acceptSnapshot(new ZookeeperSnapshot(tree(Map.of(path, raw("value"))), codec));
        cache.beginTest();
        Map<String, Object> snapshot = cache.getCurrentSnapshot();
        cache.endTest();
        Mockito.verifyNoInteractions(source);
        Mockito.verifyNoInteractions(changes);
        return "size=" + snapshot.size();
    }

    /**
     * Checks that an unchanged pending result still establishes a missing baseline.
     *
     * @return snapshot size after the full synchronized read
     */
    public String pendingNoneReadsFull() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-none");
        ZookeeperTreeSource source = source();
        ZookeeperChangeSource changes = changeSource();
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED))
                .thenReturn(tree(Map.of(path, raw("value"))));
        ZookeeperStateCache cache = cache(source, changes);
        cache.useChange(new ZookeeperChange.Unchanged());
        Map<String, Object> snapshot = cache.getCurrentSnapshot();
        Mockito.verify(changes).start();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED);
        return "size=" + snapshot.size();
    }

    /**
     * Checks that a lost watch without a cached tree reads the full subtree after a drain.
     *
     * @return snapshot size after the full drained read
     */
    public String pendingLostReadsFull() throws Exception {
        ZookeeperPath path = new ZookeeperPath("/test/cache-lost");
        ZookeeperTreeSource source = source();
        Mockito.when(source.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED))
                .thenReturn(tree(Map.of(path, raw("value"))));
        ZookeeperStateCache cache = cache(source, changeSource());
        cache.useChange(new ZookeeperChange.Lost());
        Map<String, Object> snapshot = cache.getCurrentSnapshot();
        Mockito.verify(source).read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.DRAINED);
        return "size=" + snapshot.size();
    }

    /**
     * Checks that only a non-empty executed plan is credited to the change source.
     *
     * @return the active tracking flag
     */
    public String creditPolicy() {
        ZookeeperChangeSource changes = changeSource();
        Mockito.when(changes.isActive()).thenReturn(true);
        ZookeeperStateCache cache = cache(source(), changes);
        cache.creditOwnMutations(null);
        cache.creditOwnMutations(new ZookeeperPlan(List.of()));
        cache.creditOwnMutations(new ZookeeperPlan(List.of(
                new ZookeeperMutation.Create(new ZookeeperPath("/test/cache-credit"),
                        null, false, true))));
        Mockito.verify(changes, Mockito.times(1)).credit(Mockito.any(ZookeeperPlan.class));
        return "active=" + cache.isTrackingActive();
    }

    private Map<String, Object> refreshDeleteOnly(ZookeeperTree tree, ZookeeperPath deleted)
            throws Exception {
        ZookeeperStateCache cache = cache(source(), changeSource());
        cache.beginTest();
        cache.acceptSnapshot(new ZookeeperSnapshot(tree, codec));
        cache.useChange(change(Set.of(deleted), true));
        Map<String, Object> result = cache.getCurrentSnapshot();
        cache.endTest();
        return result;
    }

    private ZookeeperStateCache cache(ZookeeperTreeSource source, ZookeeperChangeSource changes) {
        return new ZookeeperStateCache(source, codec, changes);
    }

    private ZookeeperTreeSource source() {
        return Mockito.mock(ZookeeperTreeSource.class);
    }

    private ZookeeperChangeSource changeSource() {
        return Mockito.mock(ZookeeperChangeSource.class);
    }

    private ZookeeperChange change(Set<ZookeeperPath> paths, boolean deleteOnly) {
        ZookeeperPathSet pathSet = new ZookeeperPathSet(paths);
        return deleteOnly
                ? new ZookeeperChange.Deleted(pathSet)
                : new ZookeeperChange.Changed(pathSet);
    }

    private ZookeeperTree tree(Map<ZookeeperPath, ZookeeperRawNode> nodes) {
        return tree(nodes, new ZookeeperCoverage.Complete());
    }

    private ZookeeperTree tree(Map<ZookeeperPath, ZookeeperRawNode> nodes,
                               ZookeeperCoverage coverage) {
        return new ZookeeperTree(root, new ZookeeperRawNode(null, false), nodes, coverage);
    }

    private ZookeeperRawNode raw(String value) {
        return new ZookeeperRawNode(value.getBytes(StandardCharsets.UTF_8), false);
    }
}
