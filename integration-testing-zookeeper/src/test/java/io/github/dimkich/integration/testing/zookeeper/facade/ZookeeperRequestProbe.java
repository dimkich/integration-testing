package io.github.dimkich.integration.testing.zookeeper.facade;

import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.storage.diff.ObjectsDifference;
import io.github.dimkich.integration.testing.zookeeper.ZookeeperWaitCompletion;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyResult;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChange;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperCoverage;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathPolicy;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTree;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperChangeTracker;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperSeeder;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTestDataStorage;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTreeReader;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.WatchedEvent;
import org.apache.zookeeper.Watcher;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Test probe of the request batching of the framework client.
 * <p>
 * The probe runs the optimized reader and seeder over request wrappers around the regular
 * framework client, so it can count the network requests, forbid a full-tree read where only a
 * partial read is expected, and simulate a concurrent change between the read and the batched
 * write. A wrapper shares the framework session, so a probe does not pay for a separate session
 * lifecycle. All setup and cleanup goes through the regular framework client.
 */
@SuppressWarnings({"ResultOfMethodCallIgnored", "SameParameterValue", "TryFinallyCanBeTryWithResources"})
public class ZookeeperRequestProbe {

    private final ZookeeperClient client;
    private final ZookeeperConnectionProperties connection;
    private final ZookeeperNodeSerde codec;
    private final ZookeeperPathPolicy policy;
    private final ZookeeperRoot root;
    private final ZookeeperScope scope;
    private final ZookeeperReservedPaths reservedPaths;
    private final ObjectsDifference objectsDifference;
    private final InitializationService initializationService;

    /**
     * Creates a probe.
     *
     * @param client                regular framework client used for setup and verification
     * @param connection            connection properties
     * @param codec                 path-aware node serde
     * @param policy                managed path policy
     * @param root                  managed subtree boundary
     * @param reservedPaths         reserved subtrees of the framework namespace
     * @param objectsDifference     diff engine
     * @param initializationService initialization service used by a storage diff
     */
    public ZookeeperRequestProbe(ZookeeperClient client, ZookeeperConnectionProperties connection,
                                 ZookeeperNodeSerde codec, ZookeeperPathPolicy policy, ZookeeperRoot root,
                                 ZookeeperReservedPaths reservedPaths,
                                 ObjectsDifference objectsDifference,
                                 InitializationService initializationService) {
        this.client = client;
        this.connection = connection;
        this.codec = codec;
        this.policy = policy;
        this.root = root;
        this.scope = new ZookeeperScope(root, policy);
        this.reservedPaths = reservedPaths;
        this.objectsDifference = objectsDifference;
        this.initializationService = initializationService;
    }

    /**
     * Reads a known tree and returns the number of nodes, syncs and batched read requests.
     * <p>
     * The expected tree is one node at the first level, three at the second and two at the third,
     * so a single request per level gives four read requests plus one sync.
     *
     * @return {@code nodes=<n>,syncs=<n>,batches=<n>} or the simple name of the failure
     */
    public String readCost() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/cost", "cost");
            create("/test/cost/a", "a");
            create("/test/cost/b", "b");
            create("/test/cost/c", "c");
            create("/test/cost/a/x", "x");
            create("/test/cost/a/y", "y");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(
                    new ZookeeperPathClientAdapter(counting), codec, scope);
            Map<String, Object> snapshot = reader.snapshot();
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            ZookeeperTreeReader configured = new ZookeeperTreeReader(counting, codec, scope,
                    new ZookeeperBatchSettings(1, 1, 0, 0));
            configured.snapshot();
            return "nodes=" + snapshot.size() + ",syncs=" + syncs
                    + ",batches=" + batches
                    + ",configuredBatches=" + (counting.getBatches() - batches);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies an additive declaration while an unrelated subtree exists.
     * <p>
     * Reads outside the declared paths are rejected by the dedicated client, so the probe fails
     * when the seeder reads the whole managed tree instead of the declared nodes.
     *
     * @param path declarable node path
     * @param data node data
     * @return {@code ok} or the simple name of the failure
     */
    public String applyAdditiveWithNoise(String path, String data) {
        LimitedClient limited = null;
        try {
            clearRoot();
            create("/test/noise", "noise");
            create("/test/noise/a", "a");
            create("/test/noise/b", "b");
            Set<String> allowed = new LinkedHashSet<>();
            allowed.add(root.path().value());
            ZookeeperPath declaredPath = new ZookeeperPath(path);
            allowed.add(path);
            allowed.addAll(declaredPath.ancestors().stream().map(ZookeeperPath::value).toList());
            limited = new LimitedClient(client, allowed);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(limited, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(limited, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put(path, data);
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return client.getData(path) == null ? "missing" : "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (limited != null) {
                limited.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies two independent declarations through the batched write path.
     * <p>
     * The dedicated client rejects a single-node create, so the probe fails when the seeder
     * stops batching the changes.
     *
     * @param first  first node path
     * @param second second node path
     * @return {@code ok} or the simple name of the failure
     */
    public String applyBatched(String first, String second) {
        BatchOnlyClient batchOnly = null;
        try {
            clearRoot();
            batchOnly = new BatchOnlyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(batchOnly, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(batchOnly, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put(first, "one");
            declared.put(second, "two");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return client.getData(first) != null && client.getData(second) != null ? "ok" : "missing";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (batchOnly != null) {
                batchOnly.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration while the first batch reports a concurrent create.
     *
     * @param first  first node path
     * @param second second node path
     * @return {@code ok} or the simple name of the failure
     */
    public String applyWithNodeExistsRace(String first, String second) {
        return applyWithRace(first, second, true);
    }

    /**
     * Removes the whole tree while the first batch reports a vanished node.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyWithNoNodeRace() {
        FailingClient failing = null;
        try {
            clearRoot();
            create("/test/delete-race-one", "one");
            create("/test/delete-race-two", "two");
            failing = new FailingClient(client, 1, false);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            seeder.apply(empty, empty, ZookeeperApplyMode.FULL);
            return client.getChildren(root.path().value()).isEmpty() ? "ok" : "not-empty";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies an authoritative declaration while a managed node contains an ignored child.
     *
     * @return {@code IllegalStateException} when the protected child is reported
     */
    public String applyRejectsIgnoredChild() {
        try {
            deleteTree(client, new ZookeeperPath("/test/a"));
            create("/test/a", "parent");
            create("/test/a/keep", "keep");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            try {
                seeder.apply(empty, empty, ZookeeperApplyMode.FULL);
                return "no-failure";
            } catch (IllegalStateException e) {
                return e.getClass().getSimpleName();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            try {
                deleteTree(client, new ZookeeperPath("/test/a"));
            } catch (Exception ignored) {
                // The cleanup of the protected child is a best-effort operation.
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads a changed result without a cached tree, as after a failed storage operation.
     *
     * @return the number of nodes in the full drained read
     */
    public String changedRefreshWithoutTree() {
        try {
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            return "nodes=" + reader.readAfterDrain().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies an authoritative declaration while the first batch reports a non-empty parent.
     * <p>
     * The conflict is retryable: the tree must be read again and the deletion plan rebuilt.
     *
     * @return {@code ok} when the nodes were removed
     */
    public String applyWithNotEmptyRace() {
        NotEmptyClient failing = null;
        try {
            clearRoot();
            create("/test/notempty-one", "one");
            create("/test/notempty-two", "two");
            failing = new NotEmptyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            seeder.apply(empty, empty, ZookeeperApplyMode.FULL);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears the subtree while the first single delete reports a non-empty parent.
     *
     * @return {@code ok} when the node was removed
     */
    public String clearWithNotEmptyRace() {
        NotEmptyClient failing = null;
        try {
            clearRoot();
            create("/test/notempty-clear", "value");
            failing = new NotEmptyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            seeder.clearAll();
            return client.getData("/test/notempty-clear") == null ? "ok" : "present";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Repeats an additive apply after a concurrent create, so the retry reads only the declared
     * paths. The returned tree must still be complete: the caller uses it as the next baseline.
     *
     * @return whether the result is complete and still contains the undeclared node
     */
    public String additiveRetryKeepsCompleteResult() {
        FailingClient failing = null;
        try {
            clearRoot();
            create("/test/retry-keep", "keep");
            failing = new FailingClient(client, 1, true);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            ZookeeperSnapshot known = new ZookeeperSnapshot(reader.read(), codec);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/retry-a", "a");
            declared.put("/test/retry-b", "b");
            ZookeeperApplyResult result = seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE, known);
            boolean complete = result.snapshot() != null && result.snapshot().isComplete();
            boolean keep = result.snapshot() != null
                    && result.snapshot().getNode(new ZookeeperPath("/test/retry-keep")) != null;
            return "complete=" + complete + ",keep=" + keep;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Repeats an additive apply after a batch that was committed but reported as failed.
     * <p>
     * The retry plan is empty because the declared nodes are already present. The result must be
     * the fresh partial retry read, so the stale known snapshot cannot hide the committed nodes and
     * the storage reads a full baseline instead.
     *
     * @return completeness, visibility of the committed nodes and the applied flag
     */
    public String additiveCommittedRetryKeepsFreshState() {
        CommittingFailingClient failing = null;
        try {
            clearRoot();
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSnapshot known = new ZookeeperSnapshot(reader.read(), codec);
            failing = new CommittingFailingClient(client);
            ZookeeperTreeReader failingReader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, failingReader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/committed-a", "a");
            declared.put("/test/committed-b", "b");
            ZookeeperApplyResult result = seeder.apply(declared, declared,
                    ZookeeperApplyMode.ADDITIVE, known);
            ZookeeperSnapshot snapshot = result.snapshot();
            boolean complete = snapshot != null && snapshot.isComplete();
            boolean visible = snapshot != null
                    && snapshot.getNode(new ZookeeperPath("/test/committed-a")) != null
                    && snapshot.getNode(new ZookeeperPath("/test/committed-b")) != null;
            return "complete=" + complete + ",visible=" + visible
                    + ",applied=" + result.applied();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Creates missing ancestors of a managed root that is not a direct child of the server root.
     *
     * @return {@code ok} when the deep node was written
     */
    public String deepRootCreatesAncestors() {
        try {
            clearRoot();
            ZookeeperRoot deepRoot = new ZookeeperRoot(new ZookeeperPath("/test/deep-root/child"));
            ZookeeperScope deepScope = scopeOf(deepRoot);
            ZookeeperTreeReader deepReader = new ZookeeperTreeReader(client, codec, deepScope);
            ZookeeperSeeder deepSeeder = new ZookeeperSeeder(client, deepReader, codec, deepScope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/deep-root/child/node", "value");
            deepSeeder.apply(declared, declared, ZookeeperApplyMode.FULL);
            return client.getData("/test/deep-root/child/node") == null ? "missing" : "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            clearRootQuietly();
        }
    }

    /**
     * Clears the subtree while a managed node contains an ignored child.
     * <p>
     * The deletion cannot be completed without removing the protected subtree, so the seeder must
     * fail with an explanatory state error instead of retrying a bare {@code NotEmptyException}.
     *
     * @return {@code IllegalStateException} when the protected child is reported
     */
    public String clearRejectsIgnoredChild() {
        try {
            deleteTree(client, new ZookeeperPath("/test/a"));
            create("/test/a", "parent");
            create("/test/a/keep", "keep");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            try {
                seeder.clearAll();
                return "no-failure";
            } catch (IllegalStateException e) {
                return e.getClass().getSimpleName();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            try {
                deleteTree(client, new ZookeeperPath("/test/a"));
            } catch (Exception ignored) {
                // The cleanup of the protected child is a best-effort operation.
            }
            clearRootQuietly();
        }
    }

    private String applyWithRace(String first, String second, boolean nodeExists) {
        FailingClient failing = null;
        try {
            clearRoot();
            failing = new FailingClient(client, 1, nodeExists);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put(first, "one");
            declared.put(second, "two");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return client.getData(first) != null && client.getData(second) != null ? "ok" : "missing";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads a wide tree and returns the number of nodes and batched requests.
     * <p>
     * A level with more than one read batch exercises the merge of chunk results; the same tree
     * is created through the batched write path, so the batching of writes is covered as well.
     *
     * @param count number of children below {@code /test/wide}
     * @return {@code nodes=<n>,syncs=<n>,batches=<n>} or the simple name of the failure
     */
    public String readCostWide(int count) {
        CountingClient counting = null;
        try {
            clearRoot();
            List<ZookeeperMutation> mutations = new ArrayList<>();
            mutations.add(new ZookeeperMutation.Create( new ZookeeperPath("/test/wide"), bytes("wide"), false, false));
            for (int i = 0; i < count; i++) {
                mutations.add(new ZookeeperMutation.Create( new ZookeeperPath(String.format("/test/wide/n%03d", i)), bytes("v"), false, false));
            }
            client.applyMutations(mutations);
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperTree tree = reader.read();
            return "nodes=" + tree.size() + ",syncs=" + counting.getSyncs()
                    + ",batches=" + counting.getBatches();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Builds a wide tree and clears it through a counting client.
     * <p>
     * The cleanup must traverse the tree level by level, so the number of read requests depends
     * on the depth and the level width, not on the number of nodes.
     *
     * @param count number of children below {@code /test/clear-wide}
     * @return {@code batches=<n>} or the simple name of the failure
     */
    public String clearCostWide(int count) {
        CountingClient counting = null;
        try {
            clearRoot();
            List<ZookeeperMutation> mutations = new ArrayList<>();
            mutations.add(new ZookeeperMutation.Create( new ZookeeperPath("/test/clear-wide"), bytes("wide"), false, false));
            for (int i = 0; i < count; i++) {
                mutations.add(new ZookeeperMutation.Create( new ZookeeperPath(
                        String.format("/test/clear-wide/n%03d", i)), bytes("v"), false, false));
            }
            client.applyMutations(mutations);
            counting = new CountingClient(client);
            clearRoot(counting);
            return "batches=" + counting.getBatches();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads many requested paths and returns the number of partial read requests.
     * <p>
     * A partial read sends one operation per path, so 512 paths fit into one request and a
     * larger set is split. The paths do not exist, so no node data is transferred.
     *
     * @param count number of requested paths
     * @return {@code nodes=<n>,partials=<n>,syncs=<n>} or the simple name of the failure
     */
    public String readPartialCost(int count) {
        CountingClient counting = null;
        try {
            clearRoot();
            List<ZookeeperPath> paths = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                paths.add(new ZookeeperPath(String.format("/test/partial-wide/n%03d", i)));
            }
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperTree tree = reader.readAfterDrain(new ZookeeperPathSet(paths));
            int partials = counting.getPartials();
            List<ZookeeperPath> configuredPaths = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                configuredPaths.add(new ZookeeperPath(
                        String.format("/test/partial-configured/n%03d", i)));
            }
            ZookeeperTreeReader configured = new ZookeeperTreeReader(counting, codec, scope,
                    new ZookeeperBatchSettings(0, 2, 0, 0));
            configured.readAfterDrain(new ZookeeperPathSet(configuredPaths));
            return "nodes=" + tree.size() + ",partials=" + partials
                    + ",syncs=" + counting.getSyncs()
                    + ",configuredPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with many nodes through the seeder.
     * <p>
     * The plan and the partial read are split into several batches, so the probe proves that
     * the batching works beyond a single request.
     *
     * @param count number of declared children below {@code /test/many}
     * @return {@code created=<n>} or the simple name of the failure
     */
    public String applyMany(int count) {
        BatchOnlyClient batchOnly = null;
        try {
            clearRoot();
            batchOnly = new BatchOnlyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(batchOnly, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(batchOnly, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                declared.put(String.format("/test/many/%03d", i), "v");
            }
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "created=" + client.getChildren("/test/many").size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (batchOnly != null) {
                batchOnly.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Updates two existing nodes in one additive declaration.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyBatchedUpdates() {
        try {
            clearRoot();
            create("/test/update-a", "old-a");
            create("/test/update-b", "old-b");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/update-a", "new-a");
            declared.put("/test/update-b", "new-b");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "new-a".equals(data("/test/update-a")) && "new-b".equals(data("/test/update-b"))
                    ? "ok" : "not-updated";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            clearRootQuietly();
        }
    }

    /**
     * Performs a creation, an update, a deletion and a deep creation through the framework connection,
     * so the incremental merge must combine all of them into one diff.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String incrementalMutations() {
        try {
            client.create("/test/inc/b", bytes("two"), false);
            client.setData("/test/inc/a", bytes("updated"));
            client.delete("/test/inc/b");
            client.create("/test/inc/c", null, false);
            client.create("/test/inc/c/d", bytes("deep"), false);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Merges a changed node whose parent is missing from the cached tree, so the caller must fall
     * back to a full read.
     *
     * @return {@code full-read} when the merge is rejected
     */
    public String mergeRejectsMissingParent() {
        ZookeeperPath child = new ZookeeperPath("/test/merge/child");
        ZookeeperTree current = new ZookeeperTree(root, new ZookeeperRawNode(null, false), Map.of());
        ZookeeperTree partial = new ZookeeperTree(root, new ZookeeperRawNode(null, false),
                Map.of(child, new ZookeeperRawNode(bytes("v"), false)),
                new ZookeeperCoverage.Partial(new ZookeeperPathSet(List.of(child))));
        ZookeeperSnapshot merged = new ZookeeperSnapshot(current, codec).updatedBy(partial, codec);
        return merged == null ? "full-read" : "merged";
    }

    /**
     * Merges a partial read that reports a deleted managed root.
     *
     * @return {@code nodes=<n>,root=<true|false>}
     */
    public String mergeRootDeletion() {
        ZookeeperTree current = new ZookeeperTree(root, new ZookeeperRawNode(null, false),
                Map.of(new ZookeeperPath("/test/gone"), new ZookeeperRawNode(bytes("v"), false)));
        ZookeeperPathSet paths = new ZookeeperPathSet(
                List.of(root.path(), new ZookeeperPath("/test/gone")));
        ZookeeperTree partial = new ZookeeperTree(root, null, Map.of(),
                new ZookeeperCoverage.Partial(paths));
        ZookeeperSnapshot merged = new ZookeeperSnapshot(current, codec).updatedBy(partial, codec);
        if (merged == null) {
            return "null";
        }
        return "nodes=" + merged.size() + ",root=" + merged.hasRoot();
    }

    /**
     * Creates a parent and two children in one batched write, so the incremental merge must see
     * an event for every node of the transaction.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String incrementalBatchCreate() {
        try {
            client.applyMutations(List.of(
                    new ZookeeperMutation.Create( new ZookeeperPath("/test/batch"), null, false, false),
                    new ZookeeperMutation.Create( new ZookeeperPath("/test/batch/one"), bytes("one"), false, false),
                    new ZookeeperMutation.Create( new ZookeeperPath("/test/batch/two"), bytes("two"), false, false)));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Deletes a subtree through the framework connection, so the incremental merge must remove
     * the parent and its descendants and the diff must collapse them into one delete.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String incrementalSubtreeDelete() {
        try {
            client.delete("/test/sub/b");
            client.delete("/test/sub/a");
            client.delete("/test/sub");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Removes a single node through {@link ZookeeperSeeder#clearAll()}.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String clearAllSingle() {
        try {
            clearRoot();
            create("/test/single", "value");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            seeder.clearAll();
            return client.getChildren(root.path().value()).isEmpty() ? "ok" : "not-empty";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            clearRootQuietly();
        }
    }

    /**
     * Clears two nodes while the first batch reports a vanished node.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String clearAllRace() {
        FailingClient failing = null;
        try {
            clearRoot();
            create("/test/clear-race-one", "one");
            create("/test/clear-race-two", "two");
            failing = new FailingClient(client, 1, false);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            seeder.clearAll();
            return client.getChildren(root.path().value()).isEmpty() ? "ok" : "not-empty";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies an additive declaration while the first partial read loses the connection.
     *
     * @param path declared node path
     * @param data node data
     * @return {@code ok} or the simple name of the failure
     */
    public String applyAdditiveWithReadFailure(String path, String data) {
        FailingReadClient failing = null;
        try {
            clearRoot();
            failing = new FailingReadClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put(path, data);
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return client.getData(path) == null ? "missing" : "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads a tree while the first level reports a child that vanished between levels.
     *
     * @return {@code nodes=<n>} or the simple name of the failure
     */
    public String readWithVanishedChild() {
        VanishingClient vanishing = null;
        try {
            clearRoot();
            create("/test/missing", "parent");
            create("/test/missing/child", "child");
            vanishing = new VanishingClient(client, "/test/missing/child");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(vanishing, codec, scope);
            return "nodes=" + reader.read().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (vanishing != null) {
                vanishing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads a full tree without a sync and falls back to a synchronized read when a node vanishes
     * during the walk.
     *
     * @return {@code nodes=<n>} or the simple name of the failure
     */
    public String readAfterDrainFallsBack() {
        VanishingClient vanishing = null;
        try {
            clearRoot();
            create("/test/drain-fallback", "parent");
            create("/test/drain-fallback/child", "child");
            vanishing = new VanishingClient(client, "/test/drain-fallback/child");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(vanishing, codec, scope);
            return "nodes=" + reader.readAfterDrain().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (vanishing != null) {
                vanishing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reads only one path without a sync, then repeats the read through a connection-loss
     * fallback.
     *
     * @return {@code nodes=<n>,syncs=<n>,fallbackNodes=<n>} or the simple name of the failure
     */
    public String readAfterDrainPartial() {
        CountingClient counting = null;
        FailingReadClient failing = null;
        try {
            clearRoot();
            create("/test/drain-partial", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperTree tree = reader.readAfterDrain(
                    new ZookeeperPathSet(List.of(new ZookeeperPath("/test/drain-partial"))));
            int nodes = tree.size();
            int syncs = counting.getSyncs();
            failing = new FailingReadClient(client);
            ZookeeperTreeReader fallbackReader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperTree fallback = fallbackReader.readAfterDrain(
                    new ZookeeperPathSet(List.of(new ZookeeperPath("/test/drain-partial"))));
            return "nodes=" + nodes + ",syncs=" + syncs
                    + ",fallbackNodes=" + fallback.size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a full declaration and then takes the baseline through the storage.
     * <p>
     * The full apply already knows the whole resulting tree, so the baseline must not read the
     * server. A direct data change afterward must still be visible in the diff.
     *
     * @return {@code prepare=<cached|read>,diff=<n>} or the simple name of the failure
     */
    public String preparedBaselineReused() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/prepared", "value");
            storage.applyInit(declared, declared, true);
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.prepareForTest();
            String prepare = counting.getSyncs() == syncs && counting.getBatches() == batches
                    ? "cached" : "read";
            client.setData("/test/prepared", bytes("changed"));
            return "prepare=" + prepare + ",diff=" + storage.getDiff().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration that already matches the server and then takes the baseline.
     * <p>
     * Even without writes the full apply read the whole tree, so the baseline is cached too.
     *
     * @return {@code prepare=<cached|read>} or the simple name of the failure
     */
    public String noChangesFullApplyReusesBaseline() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/prepared", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/prepared", "value");
            storage.applyInit(declared, declared, true);
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.prepareForTest();
            return "prepare=" + (counting.getSyncs() == syncs && counting.getBatches() == batches
                    ? "cached" : "read");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a full declaration followed by an additive one and then takes the baseline.
     * <p>
     * An additive apply merges its changed entries into the known tree, so the resulting complete
     * tree becomes the cached baseline without another read.
     *
     * @return {@code prepare=<read|cached>} or the simple name of the failure
     */
    public String additiveApplyKeepsBaseline() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> full = new LinkedHashMap<>();
            full.put("/test/one", "one");
            storage.applyInit(full, full, true);
            Map<Object, Object> changed = new LinkedHashMap<>();
            changed.put("/test/two", "two");
            storage.applyInit(changed, changed, false);
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.prepareForTest();
            return "prepare=" + (counting.getSyncs() != syncs || counting.getBatches() != batches
                    ? "read" : "cached");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Switches a node from ephemeral to persistent through a client that rejects a single-node
     * creation, so the deletion and the creation must be sent as one batched transaction.
     *
     * @return {@code ok}, {@code wrong-mode} or the simple name of the failure
     */
    public String modeSwitchUsesBatch() {
        BatchOnlyClient batchOnly = null;
        try {
            clearRoot();
            client.create("/test/switch", bytes("old"), true);
            batchOnly = new BatchOnlyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(batchOnly, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(batchOnly, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/switch", "new");
            seeder.apply(declared, declared, ZookeeperApplyMode.FULL);
            ZookeeperRawNode node = client.getData("/test/switch");
            if (node == null) {
                return "missing";
            }
            boolean persistent = !node.ephemeral();
            boolean data = node.data() != null
                    && "new".equals(new String(node.data(), StandardCharsets.UTF_8));
            return persistent && data ? "ok" : "wrong-mode";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (batchOnly != null) {
                batchOnly.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a single additive create while another writer creates the same node between the
     * partial read and the creation.
     * <p>
     * The batched path is not used for one mutation, so the creation reports {@code NodeExists} and
     * the seeder must fall back to updating the node created by the concurrent writer.
     *
     * @return {@code ok}, {@code wrong-data} or the simple name of the failure
     */
    public String applyExplicitCreateRace() {
        RacingCreateClient racing = null;
        try {
            clearRoot();
            racing = new RacingCreateClient(client, client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(racing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(racing, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/create-race", "new");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "new".equals(data("/test/create-race")) ? "ok" : "wrong-data";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (racing != null) {
                racing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a single explicit create while another writer creates the same path with the other
     * ephemeral mode.
     * <p>
     * Updating the data through the fallback would silently keep the wrong mode, so the seeder must
     * rebuild the plan with an atomic delete and create.
     *
     * @return {@code ok} when the resulting node is persistent with the declared data
     */
    public String applyModeRace() {
        RacingEphemeralClient racing = null;
        try {
            clearRoot();
            racing = new RacingEphemeralClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(racing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(racing, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/mode-race", "new");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            ZookeeperRawNode node = client.getData("/test/mode-race");
            if (node == null) {
                return "missing";
            }
            String data = node.data() == null ? null : new String(node.data(), StandardCharsets.UTF_8);
            return !node.ephemeral() && "new".equals(data) ? "ok" : "wrong-mode";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (racing != null) {
                racing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a full declaration whose implicit parent already exists with data.
     * <p>
     * The parent is not managed by the declaration, so its data must be kept in the prepared
     * baseline; otherwise the unchanged parent would appear in the diff.
     *
     * @return {@code prepare=<cached|read>,diff=<n>} or the simple name of the failure
     */
    public String implicitParentDataIsKept() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/parent", "parent");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/parent/child", "child");
            storage.applyInit(declared, declared, true);
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.prepareForTest();
            String prepare = counting.getSyncs() == syncs && counting.getBatches() == batches
                    ? "cached" : "read";
            return "prepare=" + prepare + ",diff=" + storage.getDiff().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration while the test is already in progress.
     * <p>
     * Such an apply may be followed by more test writes, so it must not seed the next baseline;
     * the next prepare has to read the server.
     *
     * @return {@code prepare=<read|cached>} or the simple name of the failure
     */
    public String applyDuringTestDoesNotSeedBaseline() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/during-test", "value");
            storage.applyInit(declared, declared, true);
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            int partials = counting.getPartials();
            storage.prepareForTest();
            return "prepare=" + (counting.getSyncs() != syncs || counting.getBatches() != batches
                    || counting.getPartials() != partials ? "read" : "cached");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears the tree through the storage and then takes the baseline.
     * <p>
     * The managed tree is empty after the clear, so the baseline is known without a read.
     *
     * @return {@code prepare=<cached|read>} or the simple name of the failure
     */
    public String clearAllPreparesBaseline() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/clear-cache", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.clearAll();
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.prepareForTest();
            return "prepare=" + (counting.getSyncs() == syncs && counting.getBatches() == batches
                    ? "cached" : "read");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails a declaration apply and checks that the cached tree is invalidated, so the next
     * baseline is read from the server.
     *
     * @return {@code prepare=<read|cached>} or the simple name of the failure
     */
    public String storageApplyFailureRecovers() {
        BrokenCreateClient broken = null;
        try {
            clearRoot();
            broken = new BrokenCreateClient(client, "/test/apply-failure");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(broken, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(broken, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(broken, reader, seeder);
            storage.prepareForTest();
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/apply-failure", "value");
            try {
                storage.applyInit(declared, declared, true);
                return "no-failure";
            } catch (KeeperException.NoNodeException e) {
                // The application is expected to exhaust its retries.
            }
            int syncs = broken.getSyncs();
            int batches = broken.getBatches();
            storage.prepareForTest();
            return "prepare=" + (broken.getSyncs() != syncs || broken.getBatches() != batches
                    ? "read" : "cached");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (broken != null) {
                broken.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails a clear and checks that the cached tree is invalidated, so the next baseline is read
     * from the server.
     *
     * @return {@code prepare=<read|cached>} or the simple name of the failure
     */
    public String storageClearFailureRecovers() {
        BrokenDeleteClient broken = null;
        try {
            clearRoot();
            create("/test/clear-failure", "value");
            broken = new BrokenDeleteClient(client, "/test/clear-failure");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(broken, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(broken, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(broken, reader, seeder);
            storage.prepareForTest();
            try {
                storage.clearAll();
                return "no-failure";
            } catch (IllegalStateException e) {
                // The clear is expected to fail.
            }
            int syncs = broken.getSyncs();
            int batches = broken.getBatches();
            storage.prepareForTest();
            return "prepare=" + (broken.getSyncs() != syncs || broken.getBatches() != batches
                    ? "read" : "cached");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (broken != null) {
                broken.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Starts the change tracker, then checks the baseline and the diff without touching the tree.
     *
     * @return counters proving that the unchanged checks use only barrier writes
     */
    public String watchSkipsNoop() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/watch-noop", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int updates = counting.getUpdates();
            int syncs = counting.getSyncs();
            int diff = storage.getDiff().size();
            int diffUpdates = counting.getUpdates() - updates;
            int diffSyncs = counting.getSyncs() - syncs;
            storage.prepareForTest();
            int prepareUpdates = counting.getUpdates() - updates - diffUpdates;
            int prepareSyncs = counting.getSyncs() - syncs - diffSyncs;
            return "diff=" + diff + ",diffUpdates=" + diffUpdates
                    + ",diffSyncs=" + diffSyncs
                    + ",prepareUpdates=" + prepareUpdates
                    + ",prepareSyncs=" + prepareSyncs;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Changes the tree through another session, so the tracker must force a full read.
     *
     * @return counters and diff size
     */
    public String watchReadsAfterChange() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/watch-change", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int updates = counting.getUpdates();
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            int partials = counting.getPartials();
            client.setData("/test/watch-change", bytes("changed"));
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",updates=" + (counting.getUpdates() - updates)
                    + ",syncs=" + (counting.getSyncs() - syncs)
                    + ",batches=" + (counting.getBatches() - batches)
                    + ",partials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Changes a node outside the managed root, so the tracker must ignore the event.
     *
     * @return counters and diff size
     */
    public String watchIgnoresOutsideRoot() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/watch-outside", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int updates = counting.getUpdates();
            int syncs = counting.getSyncs();
            client.create("/outside-watch", bytes("outside"), false);
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",updates=" + (counting.getUpdates() - updates)
                    + ",syncs=" + (counting.getSyncs() - syncs);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            try {
                client.delete("/outside-watch");
            } catch (Exception ignored) {
                // The node was not created or was already removed.
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with writes and then checks that the diff barrier makes the tracker
     * clean, so the next apply reuses the cached tree without a read.
     *
     * @return counters proving that the apply path synchronized the tracker and reused the tree
     */
    public String watchApplyKeepsTrackerClean() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/watch-apply", "value");
            storage.applyInit(declared, declared, true);
            int updates = counting.getUpdates();
            int syncs = counting.getSyncs();
            storage.prepareForTest();
            int prepareUpdates = counting.getUpdates() - updates;
            int prepareSyncs = counting.getSyncs() - syncs;
            int partials = counting.getPartials();
            int diff = storage.getDiff().size();
            int diffUpdates = counting.getUpdates() - updates - prepareUpdates;
            int diffPartials = counting.getPartials() - partials;
            int applyUpdates = counting.getUpdates();
            int applySyncs = counting.getSyncs();
            int applyBatches = counting.getBatches();
            int applyPartials = counting.getPartials();
            storage.applyInit(declared, declared, true);
            return "prepareUpdates=" + prepareUpdates
                    + ",prepareSyncs=" + prepareSyncs
                    + ",diffUpdates=" + diffUpdates
                    + ",diffPartials=" + diffPartials
                    + ",diff=" + diff
                    + ",applyUpdates=" + (counting.getUpdates() - applyUpdates)
                    + ",applySyncs=" + (counting.getSyncs() - applySyncs)
                    + ",applyBatches=" + (counting.getBatches() - applyBatches)
                    + ",applyPartials=" + (counting.getPartials() - applyPartials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with writes and then applies a different one, so the second apply must
     * plan its changes against the cached tree without a read.
     *
     * @return counters proving that the application reused the cached tree
     */
    public String watchApplyPlansFromCachedTree() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> first = new LinkedHashMap<>();
            first.put("/test/watch-delta", "one");
            storage.applyInit(first, first, true);
            storage.prepareForTest();
            storage.getDiff();
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            int partials = counting.getPartials();
            Map<Object, Object> second = new LinkedHashMap<>(first);
            second.put("/test/watch-delta-child", "two");
            storage.applyInit(second, second, true);
            return "syncs=" + (counting.getSyncs() - syncs)
                    + ",batches=" + (counting.getBatches() - batches)
                    + ",partials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with writes and then takes the diff without touching the tree.
     * <p>
     * The events of the applied writes are credited to the tracker, so the diff must not read
     * the tree and must stay empty.
     *
     * @return counters proving that the own writes did not cause a read
     */
    public String watchApplySkipsSelfWriteRead() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/self-write", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            int updates = counting.getUpdates();
            int partials = counting.getPartials();
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffUpdates=" + (counting.getUpdates() - updates)
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration and then changes the same node through another session.
     * <p>
     * The extra event makes the credited path readable, so the change must appear in the diff.
     *
     * @return diff size and partial read count
     */
    public String watchApplyReadsExternalSamePath() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/self-write", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            client.setData("/test/self-write", bytes("changed"));
            int partials = counting.getPartials();
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration and then changes a different node through another session.
     * <p>
     * Only the external path is read; the path written by the apply stays unread.
     *
     * @return diff size, partial read count and whether the applied path was read
     */
    public String watchApplyReadsExternalOtherPath() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/self-write", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            client.create("/test/self-other", bytes("other"), false);
            int partials = counting.getPartials();
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (counting.getPartials() - partials)
                    + ",selfRead=" + counting.wasRead("/test/self-write");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration while the watch drops the event of the written node.
     * <p>
     * The credit has no matching event, so the tracker must read the path instead of trusting
     * the cached tree; the diff itself stays empty.
     *
     * @return diff size and partial read count
     */
    public String watchApplyFallsBackWhenEventLost() {
        SuppressingWatchClient suppressing = null;
        try {
            clearRoot();
            suppressing = new SuppressingWatchClient(client, "/test/lost-write");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(suppressing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(suppressing, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(suppressing, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/lost-write", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            int partials = suppressing.getPartials();
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (suppressing.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (suppressing != null) {
                suppressing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Deletes a subtree through another session and takes the diff.
     * <p>
     * Every event is a delete, so the tree is updated without reading the removed data.
     *
     * @return diff size, barrier count and partial read count
     */
    public String watchDeleteOnlySkipsRead() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/delete-only", "parent");
            create("/test/delete-only/child", "child");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int updates = counting.getUpdates();
            int partials = counting.getPartials();
            client.delete("/test/delete-only/child");
            client.delete("/test/delete-only");
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffUpdates=" + (counting.getUpdates() - updates)
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Deletes the managed root through another session and takes the diff.
     * <p>
     * A deleted root becomes an absent tree without a read.
     *
     * @return diff size and partial read count
     */
    public String watchDeleteRootSkipsRead() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/root-delete", "parent");
            create("/test/root-delete/child", "child");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int partials = counting.getPartials();
            client.delete("/test/root-delete/child");
            client.delete("/test/root-delete");
            client.delete(root.path().value());
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears a two-node tree through the storage and counts the read requests.
     * <p>
     * A successful delete batch is final, so the clear must not verify the result with a full
     * walk.
     *
     * @return sync and read batch counts
     */
    public String clearAllSkipsVerificationRead() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/clear-one", "one");
            create("/test/clear-two", "two");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int syncs = counting.getSyncs();
            int batches = counting.getBatches();
            storage.clearAll();
            return "syncs=" + (counting.getSyncs() - syncs)
                    + ",batches=" + (counting.getBatches() - batches);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears the storage during a test and takes the diff.
     * <p>
     * The clear must not be credited (it is a test change), and its deletes must still appear in
     * the diff when all events are delete events.
     *
     * @return diff size and partial read count
     */
    public String watchClearAllDuringTestKeepsDiff() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/clear-during", "value");
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            storage.prepareForTest();
            int partials = counting.getPartials();
            storage.clearAll();
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration and then deletes the written node through another session.
     * <p>
     * The extra event makes the credited path readable, but the last event is a delete, so the
     * removal is applied without a read and the diff still reports the deletion.
     *
     * @return diff size and partial read count
     */
    public String watchApplyAfterExternalDeleteKeepsDiff() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/credit-delete", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            int partials = counting.getPartials();
            client.delete("/test/credit-delete");
            int diff = storage.getDiff().size();
            return "diff=" + diff
                    + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with writes while the barrier update fails.
     * <p>
     * The credits of the applied writes must be dropped and the storage must read the whole tree
     * with a sync.
     *
     * @return diff size and sync count
     */
    public String watchBarrierFailureDropsCredits() {
        CountingBrokenBarrierClient counting = null;
        try {
            clearRoot();
            counting = new CountingBrokenBarrierClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/barrier-credit", "value");
            storage.applyInit(declared, declared, true);
            storage.prepareForTest();
            int syncs = counting.getSyncs();
            int diff = storage.getDiff().size();
            return "diff=" + diff + ",diffSyncs=" + (counting.getSyncs() - syncs);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Credits two writes of one path while only one watch event arrives.
     * <p>
     * The missing event makes the path readable instead of trusting the cached tree.
     *
     * @return check status, number of paths to read and the delete-only flag
     */
    public String watchCreditsShortfall() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            tracker.creditOwnWrites(List.of(new ZookeeperPath("/test/shortfall"), new ZookeeperPath("/test/shortfall")));
            client.create("/test/shortfall", bytes("value"), false);
            ZookeeperChange result = tracker.check();
            int paths = 0;
            boolean deleteOnly = false;
            if (result instanceof ZookeeperChange.Changed changed) {
                paths = changed.paths().size();
            } else if (result instanceof ZookeeperChange.Deleted deleted) {
                paths = deleted.paths().size();
                deleteOnly = true;
            }
            return "status=" + result.getClass().getSimpleName().toUpperCase(Locale.ROOT)
                    + ",paths=" + paths + ",deleteOnly=" + deleteOnly;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Simulates a session replacement: a new session always bumps the connection epoch, so the
     * tracker must re-register the watch and read the tree once.
     *
     * @return number of re-registrations and diff size
     */
    public String watchReRegistersAfterGenerationChange() {
        EpochClient epoch = null;
        try {
            clearRoot();
            create("/test/watch-generation", "value");
            epoch = new EpochClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(epoch, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(epoch, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(epoch, reader, seeder);
            storage.prepareForTest();
            int watches = epoch.getWatches();
            epoch.advance();
            int diff = storage.getDiff().size();
            return "reRegisters=" + (epoch.getWatches() - watches) + ",diff=" + diff;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (epoch != null) {
                epoch.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Simulates a reconnect within the same session, so the tracker must re-register the watch
     * and read the tree once.
     *
     * @return number of re-registrations and diff size
     */
    public String watchReRegistersAfterReconnect() {
        EpochClient epoch = null;
        try {
            clearRoot();
            create("/test/watch-epoch", "value");
            epoch = new EpochClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(epoch, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(epoch, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(epoch, reader, seeder);
            storage.prepareForTest();
            int watches = epoch.getWatches();
            epoch.advance();
            int diff = storage.getDiff().size();
            return "reRegisters=" + (epoch.getWatches() - watches) + ",diff=" + diff;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (epoch != null) {
                epoch.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Advances the connection epoch during the first watch registration.
     * <p>
     * The registration and the epoch read are not atomic. The tracker must detect the change,
     * register again and only then record the epoch.
     *
     * @return number of registrations and the tracker state
     */
    public String watchRegistrationChecksEpoch() {
        RaceEpochClient race = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            race = new RaceEpochClient(client);
            tracker = new ZookeeperChangeTracker(race, scope, connection, reservedPaths);
            tracker.start();
            return "watches=" + race.getWatches() + ",active=" + tracker.isActive();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (race != null) {
                race.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails watch registration, so the storage must fall back to full reads without failing.
     *
     * @return diff size of an unchanged tree
     */
    public String watchFallsBackWhenRegistrationFails() {
        FailingWatchClient failing = null;
        try {
            clearRoot();
            create("/test/watch-fallback", "value");
            failing = new FailingWatchClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(failing, reader, seeder);
            storage.prepareForTest();
            return "diff=" + storage.getDiff().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Starts a tracker on the regular framework client, so the real connection is checked.
     *
     * @return whether the watch is active and the first drain is clean
     */
    public String watchIsActive() {
        ZookeeperChangeTracker tracker = null;
        try {
            tracker = new ZookeeperChangeTracker(client, scope, connection, reservedPaths);
            tracker.start();
            boolean active = tracker.isActive();
            boolean clean = tracker.unchangedSinceLastCheck();
            return "active=" + active + ",clean=" + clean;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
        }
    }

    /**
     * Exercises the tracker lifecycle: double start, clean check, idempotent close, disabled
     * tracker and a lazy check that starts the tracker.
     *
     * @return lifecycle results
     */
    public String watchLifecycle() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperChangeTracker tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            tracker.start();
            boolean clean = tracker.unchangedSinceLastCheck();
            tracker.creditOwnWrites(List.of());
            tracker.creditOwnWrites(List.of(new ZookeeperPath("/test/lifecycle-credit")));
            tracker.close();
            tracker.close();

            ZookeeperChangeTracker idle = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            idle.close();

            ZookeeperConnectionProperties disabled = new ZookeeperConnectionProperties();
            disabled.setWatchChanges(false);
            ZookeeperChangeTracker off = new ZookeeperChangeTracker(counting, scope, disabled, reservedPaths);
            off.start();
            off.creditOwnWrites(List.of(new ZookeeperPath("/test/lifecycle-credit")));
            boolean offCheck = off.unchangedSinceLastCheck();
            off.close();

            ZookeeperChangeTracker lazy = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            boolean lazyCheck = lazy.unchangedSinceLastCheck();
            lazy.close();

            FailingWatchClient failing = new FailingWatchClient(client);
            ZookeeperChangeTracker failingTracker = new ZookeeperChangeTracker(failing, scope, connection, reservedPaths);
            boolean failedCheck = failingTracker.unchangedSinceLastCheck();
            failingTracker.close();
            failing.close();

            BrokenBarrierClient broken = new BrokenBarrierClient(client);
            ZookeeperChangeTracker brokenTracker = new ZookeeperChangeTracker(broken, scope, connection, reservedPaths);
            boolean brokenCheck = brokenTracker.unchangedSinceLastCheck();
            brokenTracker.close();
            broken.close();

            return "clean=" + clean + ",off=" + offCheck + ",lazy=" + lazyCheck
                    + ",failed=" + failedCheck + ",broken=" + brokenCheck;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Checks that closing the tracker is terminal: a later start or check must not recreate the
     * technical barrier or the watch.
     *
     * @return tracker state after close and after a repeated start
     */
    public String trackerCloseIsTerminal() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            tracker.close();
            return "active=" + tracker.isActive()
                    + ",check=" + tracker.check().getClass().getSimpleName()
                    + ",afterStart=" + afterStart(tracker);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    private boolean afterStart(ZookeeperChangeTracker tracker) {
        tracker.start();
        return tracker.isActive();
    }

    /**
     * Suppresses the barrier write, so the tracker must time out and fall back to a read.
     *
     * @return diff size
     */
    public String watchBarrierTimeout() {
        NoBarrierClient client = null;
        try {
            clearRoot();
            create("/test/watch-timeout", "value");
            client = new NoBarrierClient(this.client, 100);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(client, reader, seeder);
            storage.prepareForTest();
            return "diff=" + storage.getDiff().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (client != null) {
                client.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails the barrier write, so the tracker must fall back to a read.
     *
     * @return diff size
     */
    public String watchBarrierFailure() {
        BrokenBarrierClient client = null;
        try {
            clearRoot();
            create("/test/watch-failure", "value");
            client = new BrokenBarrierClient(this.client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(client, reader, seeder);
            storage.prepareForTest();
            return "diff=" + storage.getDiff().size();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (client != null) {
                client.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Interrupts the barrier wait, so the tracker must return a changed result.
     *
     * @return {@code unchanged=false}
     */
    public String watchInterrupted() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            Thread.currentThread().interrupt();
            boolean unchanged;
            try {
                unchanged = tracker.unchangedSinceLastCheck();
            } finally {
                Thread.interrupted();
            }
            return "unchanged=" + unchanged;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails the watch re-registration after a simulated session replacement.
     *
     * @return re-registrations and diff size
     */
    public String watchReRegisterFails() {
        EpochFailingWatchClient client = null;
        try {
            clearRoot();
            create("/test/watch-register-fail", "value");
            client = new EpochFailingWatchClient(this.client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(client, reader, seeder);
            storage.prepareForTest();
            int watches = client.getWatches();
            client.advance();
            int diff = storage.getDiff().size();
            return "reRegisters=" + (client.getWatches() - watches) + ",diff=" + diff;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (client != null) {
                client.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Checks the standard wait-completion step.
     * <p>
     * Activity must be taken without consuming the changed paths, and the following check must
     * reuse the barrier of the last step instead of writing a second one.
     *
     * @return step activity, check status, path count and barrier writes of the check
     */
    public String waitCompletionActivity() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            boolean idle = wait.awaitAndCheckActivity();
            create("/test/wait-activity", "value");
            boolean active = wait.awaitAndCheckActivity();
            int updates = counting.getUpdates();
            boolean settled = wait.awaitAndCheckActivity();
            int updatesAfterWait = counting.getUpdates();
            ZookeeperChange result = tracker.check();
            int updatesAfterCheck = counting.getUpdates();
            int paths = result instanceof ZookeeperChange.Changed changed
                    ? changed.paths().size()
                    : result instanceof ZookeeperChange.Deleted deleted ? deleted.paths().size() : 0;
            return "idle=" + idle + ",active=" + active + ",settled=" + settled
                    + ",result=" + result.getClass().getSimpleName()
                    + ",paths=" + paths
                    + ",waits=" + (updatesAfterWait - updates)
                    + ",checkBarriers=" + (updatesAfterCheck - updatesAfterWait);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Changes the connection epoch after a wait step, so the tracker must not reuse the barrier
     * of the previous session.
     *
     * @return check status and number of repeated barrier writes
     */
    public String waitCompletionRedrainsOnEpoch() {
        CountingEpochClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            counting = new CountingEpochClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            wait.awaitAndCheckActivity();
            counting.advance();
            int updates = counting.getUpdates();
            ZookeeperChange result = tracker.check();
            return "result=" + result.getClass().getSimpleName()
                    + ",redrains=" + (counting.getUpdates() - updates);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Suppresses the barrier event, so the wait-completion step must fail instead of reporting
     * a false quiescence.
     *
     * @return failure type and tracker state
     */
    public String waitCompletionFailsOnBarrierTimeout() {
        NoBarrierClient client = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            client = new NoBarrierClient(this.client, 100);
            tracker = new ZookeeperChangeTracker(client, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            try {
                return "activity=" + wait.awaitAndCheckActivity();
            } catch (Exception e) {
                return "error=" + e.getClass().getSimpleName()
                        + ",active=" + tracker.isActive();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (client != null) {
                client.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails the barrier in one wait window and recovers it before the next one, so the tracker
     * must be re-armed by {@code start}.
     *
     * @return first failure, tracker state and activity of the recovered step
     */
    public String waitCompletionRecovers() {
        RecoveringBarrierClient client = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            client = new RecoveringBarrierClient(this.client, 100);
            tracker = new ZookeeperChangeTracker(client, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            String failed;
            try {
                wait.awaitAndCheckActivity();
                failed = "ok";
            } catch (Exception e) {
                failed = e.getClass().getSimpleName();
            }
            client.recover();
            wait.start();
            boolean activity = wait.awaitAndCheckActivity();
            return "failed=" + failed + ",active=" + tracker.isActive()
                    + ",activity=" + activity;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (client != null) {
                client.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Checks that a disabled tracker makes the wait-completion step a no-op.
     *
     * @return activity, check status and request counts
     */
    public String waitCompletionDisabledIsNoop() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            counting = new CountingClient(client);
            ZookeeperConnectionProperties disabled = new ZookeeperConnectionProperties();
            disabled.setWatchChanges(false);
            tracker = new ZookeeperChangeTracker(counting, scope, disabled, reservedPaths);
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            boolean activity = wait.awaitAndCheckActivity();
            boolean check = tracker.unchangedSinceLastCheck();
            return "activity=" + activity + ",check=" + check
                    + ",creates=" + counting.getCreates()
                    + ",watches=" + counting.getWatches();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (counting != null) {
                counting.close();
            }
        }
    }

    /**
     * Runs a wait-completion step on a tracker whose watch registration failed.
     *
     * @return failure type and tracker state
     */
    public String waitCompletionUnavailable() {
        FailingWatchClient failing = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            failing = new FailingWatchClient(client);
            tracker = new ZookeeperChangeTracker(failing, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            try {
                return "activity=" + wait.awaitAndCheckActivity();
            } catch (Exception e) {
                return "error=" + e.getClass().getSimpleName() + ",active=" + tracker.isActive();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails watch re-registration before a wait-completion step.
     *
     * @return failure type and tracker state
     */
    public String waitCompletionRegistrationFails() {
        EpochFailingWatchClient failing = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            failing = new EpochFailingWatchClient(client);
            tracker = new ZookeeperChangeTracker(failing, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            failing.advance();
            try {
                return "activity=" + wait.awaitAndCheckActivity();
            } catch (Exception e) {
                return "error=" + e.getClass().getSimpleName() + ",active=" + tracker.isActive();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Fails a barrier write during a wait-completion step.
     *
     * @return failure type and tracker state
     */
    public String waitCompletionBarrierFails() {
        BrokenBarrierClient broken = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            broken = new BrokenBarrierClient(client);
            tracker = new ZookeeperChangeTracker(broken, scope, connection, reservedPaths);
            tracker.start();
            ZookeeperWaitCompletion wait = new ZookeeperWaitCompletion(tracker);
            wait.start();
            try {
                return "activity=" + wait.awaitAndCheckActivity();
            } catch (Exception e) {
                return "error=" + e.getClass().getSimpleName() + ",active=" + tracker.isActive();
            }
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (broken != null) {
                broken.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Credits mutations while tracking is enabled and disabled.
     *
     * @return {@code ok} when both no-op paths are accepted
     */
    public String creditMutationEdges() {
        CountingClient counting = null;
        ZookeeperChangeTracker tracker = null;
        ZookeeperChangeTracker disabled = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            tracker = new ZookeeperChangeTracker(counting, scope, connection, reservedPaths);
            tracker.creditOwnMutations(List.of());
            ZookeeperConnectionProperties off = new ZookeeperConnectionProperties();
            off.setWatchChanges(false);
            disabled = new ZookeeperChangeTracker(counting, scope, off, reservedPaths);
            disabled.creditOwnMutations(List.of(new ZookeeperMutation.Create(
                    new ZookeeperPath("/test/credit-off"), null, false, false)));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (disabled != null) {
                disabled.close();
            }
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies an authoritative declaration to an absent server root.
     *
     * @return whether anything was applied
     */
    public String applyAtAbsentServerRoot() {
        try {
            ZookeeperRoot serverRoot = new ZookeeperRoot(new ZookeeperPath("/"));
            ZookeeperScope serverScope = scopeOf(serverRoot);
            ZookeeperTree absent = new ZookeeperTree(serverRoot);
            ZookeeperTreeReader reader = new StubReader(client, codec, serverScope, absent);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, serverScope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            return "applied=" + seeder.apply(empty, empty, ZookeeperApplyMode.FULL,
                    new ZookeeperSnapshot(absent, codec)).applied();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a declaration without an apply mode.
     *
     * @return the simple name of the rejection
     */
    public String applyWithoutMode() {
        try {
            ZookeeperSeeder seeder = new ZookeeperSeeder(client,
                    new StubReader(client, codec, scope, new ZookeeperTree(root)), codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            seeder.apply(empty, empty, null);
            return "accepted";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies an authoritative declaration while the reader returns only a partial tree.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyOnPartialTree() {
        try {
            ZookeeperPathSet paths = new ZookeeperPathSet(
                    Set.of(new ZookeeperPath("/test/partial-tree")));
            ZookeeperSeeder seeder = new ZookeeperSeeder(client,
                    new StubReader(client, codec, scope,
                            new ZookeeperTree(root, new ZookeeperRawNode(null, false), Map.of(),
                                    new ZookeeperCoverage.Partial(paths))),
                    codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            seeder.apply(empty, empty, ZookeeperApplyMode.FULL);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a declaration while the managed root is reported as ephemeral.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyUnderEphemeralRoot() {
        try {
            ZookeeperSeeder seeder = new ZookeeperSeeder(client,
                    new StubReader(client, codec, scope,
                            new ZookeeperTree(root, new ZookeeperRawNode(null, true), Map.of())),
                    codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/ephemeral-root-child", "value");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a declaration whose implicit parent is hidden from the partial read.
     * <p>
     * The parent actually exists, so the sequential creation gets {@code NodeExists} and keeps the
     * existing parent untouched.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyWithHiddenParent() {
        HidingClient hiding = null;
        try {
            clearRoot();
            create("/test/hidden", "parent");
            create("/test/hidden/child", "child");
            hiding = new HidingClient(client, "/test/hidden");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(hiding, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(hiding, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/hidden/child", "child");
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "child".equals(data("/test/hidden/child")) ? "ok" : "missing";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (hiding != null) {
                hiding.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears the tree while every batched delete reports a vanished node.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String clearAllWithPersistentRace() {
        FailingClient failing = null;
        try {
            clearRoot();
            create("/test/clear-persistent-one", "one");
            create("/test/clear-persistent-two", "two");
            failing = new FailingClient(client, 3, false);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            seeder.clearAll();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Starts a tracker whose barrier creation is interrupted.
     *
     * @return tracker state and the restored interrupt flag
     */
    public String watchStartInterrupted() {
        InterruptingStartClient interrupting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            interrupting = new InterruptingStartClient(client);
            tracker = new ZookeeperChangeTracker(interrupting, scope, connection, reservedPaths);
            tracker.start();
            boolean interrupted = Thread.interrupted();
            return "active=" + tracker.isActive()
                    + ",check=" + tracker.check().getClass().getSimpleName()
                    + ",interrupted=" + interrupted;
        } catch (Exception e) {
            Thread.interrupted();
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (interrupting != null) {
                interrupting.close();
            }
            Thread.interrupted();
            clearRootQuietly();
        }
    }

    /**
     * Interrupts a watch re-registration after a simulated session replacement.
     *
     * @return check status, tracker state and the restored interrupt flag
     */
    public String watchReRegisterInterrupted() {
        InterruptingReRegisterClient interrupting = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            interrupting = new InterruptingReRegisterClient(client);
            tracker = new ZookeeperChangeTracker(interrupting, scope, connection, reservedPaths);
            tracker.start();
            interrupting.advance();
            ZookeeperChange result = tracker.check();
            boolean interrupted = Thread.interrupted();
            return "result=" + result.getClass().getSimpleName()
                    + ",active=" + tracker.isActive()
                    + ",interrupted=" + interrupted;
        } catch (Exception e) {
            Thread.interrupted();
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (interrupting != null) {
                interrupting.close();
            }
            Thread.interrupted();
            clearRootQuietly();
        }
    }

    /**
     * Fails watch registration by changing the connection epoch on every attempt.
     *
     * @return tracker state and registration count
     */
    public String watchRegistrationUnstable() {
        UnstableEpochClient unstable = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            unstable = new UnstableEpochClient(client);
            tracker = new ZookeeperChangeTracker(unstable, scope, connection, reservedPaths);
            tracker.start();
            return "active=" + tracker.isActive() + ",watches=" + unstable.getWatches();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (unstable != null) {
                unstable.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Reports a watch event with an invalid path.
     *
     * @return whether the tracker ignored the event and stayed active
     */
    public String watchMalformedEvent() {
        CapturingWatchClient capturing = null;
        ZookeeperChangeTracker tracker = null;
        try {
            clearRoot();
            capturing = new CapturingWatchClient(client);
            tracker = new ZookeeperChangeTracker(capturing, scope, connection, reservedPaths);
            tracker.start();
            capturing.fire(new WatchedEvent(Watcher.Event.EventType.NodeDataChanged,
                    Watcher.Event.KeeperState.SyncConnected, "relative"));
            return "active=" + tracker.isActive();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            if (capturing != null) {
                capturing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Refreshes a changed result whose partial merge rejects a missing parent.
     *
     * @return the fallback tree size and completeness
     */
    public String changedRefreshFallback() {
        try {
            ZookeeperRoot testRoot = new ZookeeperRoot(new ZookeeperPath("/test"));
            ZookeeperPath changed = new ZookeeperPath("/test/fallback/child");
            ZookeeperTree current = new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false), Map.of());
            ZookeeperPathSet changes = new ZookeeperPathSet(Set.of(changed));
            ZookeeperTree partial = new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false),
                    Map.of(changed, new ZookeeperRawNode(null, false)),
                    new ZookeeperCoverage.Partial(changes));
            ZookeeperTree full = new ZookeeperTree(testRoot, new ZookeeperRawNode(null, false), Map.of());
            ZookeeperSnapshot merged = new ZookeeperSnapshot(current, codec).updatedBy(partial, codec);
            ZookeeperSnapshot refreshed = merged != null ? merged
                    : new ZookeeperSnapshot(
                            new StubReader(client, codec, scopeOf(testRoot), full).readAfterDrain(),
                            codec);
            return "size=" + refreshed.size() + ",complete=" + refreshed.isComplete();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Clears a node while the server reports a non-empty parent without a path.
     *
     * @return {@code NotEmptyException} after the retry budget
     */
    public String clearWithPathlessNotEmpty() {
        PathlessNotEmptyClient failing = null;
        try {
            clearRoot();
            create("/test/pathless-empty", "value");
            failing = new PathlessNotEmptyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            seeder.clearAll();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Clears a node with an ignored child while the non-empty failure has no path.
     *
     * @return {@code IllegalStateException} when the protected child is reported
     */
    public String clearWithPathlessProtectedChild() {
        PathlessNotEmptyClient failing = null;
        try {
            clearRoot();
            create("/test/a", "parent");
            create("/test/a/keep", "keep");
            failing = new PathlessNotEmptyClient(client);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(failing, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(failing, reader, codec, scope);
            seeder.clearAll();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (failing != null) {
                failing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Creates an ancestor concurrently while a deep managed root is being created.
     *
     * @return {@code ok} when the ancestor race is retried
     */
    public String deepRootAncestorRace() {
        AncestorNodeExistsClient racing = null;
        try {
            clearRoot();
            ZookeeperRoot deepRoot = new ZookeeperRoot(new ZookeeperPath("/test/deep-race/child"));
            racing = new AncestorNodeExistsClient(client, "/test/deep-race");
            ZookeeperScope deepScope = scopeOf(deepRoot);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(racing, codec, deepScope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(racing, reader, codec, deepScope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/deep-race/child/node", "value");
            seeder.apply(declared, declared, ZookeeperApplyMode.FULL);
            return client.getData("/test/deep-race/child/node") == null ? "missing" : "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (racing != null) {
                racing.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Applies an additive declaration with an incomplete known tree.
     *
     * @return whether a node was applied and the resulting tree is complete
     */
    public String additiveIncompleteKnownTree() {
        try {
            clearRoot();
            ZookeeperPathSet paths = new ZookeeperPathSet(
                    Set.of(new ZookeeperPath("/test/incomplete-known")));
            ZookeeperSnapshot incomplete = new ZookeeperSnapshot(
                    new ZookeeperTree(root, new ZookeeperRawNode(null, false), Map.of(),
                            new ZookeeperCoverage.Partial(paths)), codec);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/incomplete-known", "value");
            ZookeeperApplyResult result = seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE, incomplete);
            return "applied=" + result.applied() + ",complete=" + result.snapshot().isComplete();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            clearRootQuietly();
        }
    }

    /**
     * Applies a single delete through the sequential mutation executor.
     *
     * @return {@code ok} when the node was removed
     */
    public String applySingleDelete() {
        try {
            clearRoot();
            create("/test/single-delete", "value");
            ZookeeperTreeReader reader = new ZookeeperTreeReader(client, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(client, reader, codec, scope);
            Map<Object, Object> empty = new LinkedHashMap<>();
            seeder.apply(empty, empty, ZookeeperApplyMode.FULL);
            return client.getData("/test/single-delete") == null ? "ok" : "present";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            clearRootQuietly();
        }
    }

    /**
     * Applies a declaration with change tracking disabled.
     *
     * @return {@code ok} when the disabled tracker credits no writes
     */
    public String applyWithoutWatch() {
        CountingClient counting = null;
        try {
            clearRoot();
            counting = new CountingClient(client);
            ZookeeperConnectionProperties disabled = new ZookeeperConnectionProperties();
            disabled.setWatchChanges(false);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder, disabled);
            Map<Object, Object> declared = new LinkedHashMap<>();
            declared.put("/test/no-watch", "value");
            storage.applyInit(declared, declared, true);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    /**
     * Deletes a subtree with collapsed deletes disabled.
     *
     * @return diff size and partial read count
     */
    public String diffWithoutCollapse() {
        CountingClient counting = null;
        try {
            clearRoot();
            create("/test/no-collapse", "root");
            create("/test/no-collapse/child", "child");
            counting = new CountingClient(client);
            ZookeeperConnectionProperties expanded = new ZookeeperConnectionProperties();
            expanded.setCollapseDeletedSubtrees(false);
            ZookeeperTreeReader reader = new ZookeeperTreeReader(counting, codec, scope);
            ZookeeperSeeder seeder = new ZookeeperSeeder(counting, reader, codec, scope);
            ZookeeperTestDataStorage storage = storage(counting, reader, seeder, expanded);
            storage.prepareForTest();
            int partials = counting.getPartials();
            client.delete("/test/no-collapse/child");
            client.delete("/test/no-collapse");
            int diff = storage.getDiff().size();
            return "diff=" + diff + ",diffPartials=" + (counting.getPartials() - partials);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (counting != null) {
                counting.close();
            }
            clearRootQuietly();
        }
    }

    private void create(String path, String data) throws KeeperException, InterruptedException {
        client.create(path, data.getBytes(StandardCharsets.UTF_8), false);
    }

    private String data(String path) throws KeeperException, InterruptedException {
        ZookeeperRawNode node = client.getData(path);
        return node == null || node.data() == null ? null : new String(node.data(), StandardCharsets.UTF_8);
    }

    private byte[] bytes(String data) {
        return data == null ? null : data.getBytes(StandardCharsets.UTF_8);
    }

    private ZookeeperScope scopeOf(ZookeeperRoot root) {
        return new ZookeeperScope(root, policy);
    }

    private ZookeeperTestDataStorage storage(ZookeeperClient storageClient, ZookeeperTreeReader reader,
                                             ZookeeperSeeder seeder) {
        return storage(storageClient, reader, seeder, connection);
    }

    private ZookeeperTestDataStorage storage(ZookeeperClient storageClient, ZookeeperTreeReader reader,
                                             ZookeeperSeeder seeder,
                                             ZookeeperConnectionProperties connectionProperties) {
        ZookeeperChangeTracker tracker = new ZookeeperChangeTracker(storageClient, scope,
                connectionProperties, reservedPaths);
        ZookeeperTestDataStorage storage = new ZookeeperTestDataStorage(
                "probe", seeder, reader, codec, connectionProperties, tracker, objectsDifference);
        storage.setInitializationService(initializationService);
        return storage;
    }

    private void clearRoot() throws KeeperException, InterruptedException {
        clearRoot(client);
    }

    private void clearRoot(ZookeeperClient target) throws KeeperException, InterruptedException {
        List<ZookeeperPath> paths = collectDescendants(target);
        if (!paths.isEmpty()) {
            List<ZookeeperMutation> mutations = new ArrayList<>(paths.size());
            for (ZookeeperPath path : paths) {
                mutations.add(new ZookeeperMutation.Delete(path));
            }
            try {
                target.applyMutations(mutations);
            } catch (KeeperException.NoNodeException e) {
                // A node vanished between the walk and the batch, so the atomic batch was
                // rolled back. Fall back to the tolerant per-node walk.
                for (String child : target.getChildren(root.path().value())) {
                    deleteTree(target, root.path().child(child));
                }
            }
        }
        if (!root.isServerRoot() && target.getData(root.path().value()) == null) {
            target.create(root.path().value(), null, false);
        }
    }

    /**
     * Collects every descendant of the managed root bottom-up with level-batched reads.
     * <p>
     * One read request returns the data and children of a whole level, so the cleanup does not
     * send a request per node. All subtrees are traversed, including ignored paths: the cleanup
     * removes the whole test root, not only the managed part.
     *
     * @return descendant paths, deepest first
     */
    private List<ZookeeperPath> collectDescendants(ZookeeperClient target)
            throws KeeperException, InterruptedException {
        // A cleanup level read sends two operations per path, so it stays within the server
        // multi-operation limit used by the tree reader.
        int clearLevelBatchPaths = 256;
        List<ZookeeperPath> paths = new ArrayList<>();
        List<ZookeeperPath> level = List.of(root.path());
        while (!level.isEmpty()) {
            List<ZookeeperPath> next = new ArrayList<>();
            for (int from = 0; from < level.size(); from += clearLevelBatchPaths) {
                List<ZookeeperPath> batch = level.subList(from,
                        Math.min(from + clearLevelBatchPaths, level.size()));
                ZookeeperTreeLevel result = target.readLevel(
                        batch.stream().map(ZookeeperPath::value).toList());
                for (ZookeeperPath path : batch) {
                    ZookeeperTreeLevel.Entry entry = result.get(path);
                    if (entry == null) {
                        // A concurrent cleanup already removed the node.
                        continue;
                    }
                    if (!path.equals(root.path())) {
                        paths.add(path);
                    }
                    next.addAll(entry.children());
                }
            }
            level = next;
        }
        paths.sort(Comparator.comparingInt(ZookeeperPath::depth).reversed()
                .thenComparing(Comparator.reverseOrder()));
        return paths;
    }

    private void deleteTree(ZookeeperClient target, ZookeeperPath path)
            throws KeeperException, InterruptedException {
        for (String child : target.getChildren(path.value())) {
            deleteTree(target, path.child(child));
        }
        try {
            target.delete(path.value());
        } catch (KeeperException.NoNodeException ignored) {
            // A concurrent cleanup already removed the node.
        }
    }

    private void clearRootQuietly() {
        try {
            clearRoot();
        } catch (Exception ignored) {
            // The test asserts the operation under test, not the cleanup.
        }
    }

    /**
     * Forwards client operations to the shared framework client.
     * <p>
     * A probe wrapper observes or rejects a call, but it does not need its own ZooKeeper session:
     * reusing the shared session avoids a session close round trip after every probe test. The
     * shared session is owned by the Spring context, so {@link #close()} does nothing.
     */
    private abstract static class DelegatingClient implements ZookeeperClient {

        private final ZookeeperClient delegate;

        private DelegatingClient(ZookeeperClient delegate) {
            this.delegate = delegate;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public int getConnectionTimeoutMs() {
            return delegate.getConnectionTimeoutMs();
        }

        @Override
        public void sync(String path) throws KeeperException, InterruptedException {
            delegate.sync(path);
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            delegate.addWatch(path, watcher);
        }

        @Override
        public long connectionEpoch() {
            return delegate.connectionEpoch();
        }

        @Override
        public ZookeeperRawNode getData(String path) throws KeeperException, InterruptedException {
            return delegate.getData(path);
        }

        @Override
        public List<String> getChildren(String path) throws KeeperException, InterruptedException {
            return delegate.getChildren(path);
        }

        @Override
        public ZookeeperTreeLevel readLevel(List<String> paths) throws KeeperException, InterruptedException {
            return delegate.readLevel(paths);
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
                throws KeeperException, InterruptedException {
            return delegate.readNodes(paths);
        }

        @Override
        public boolean exists(String path) throws KeeperException, InterruptedException {
            return delegate.exists(path);
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            delegate.create(path, data, ephemeral);
        }

        @Override
        public boolean setData(String path, byte[] data) throws KeeperException, InterruptedException {
            return delegate.setData(path, data);
        }

        @Override
        public void delete(String path) throws KeeperException, InterruptedException {
            delegate.delete(path);
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations)
                throws KeeperException, InterruptedException {
            delegate.applyMutations(mutations);
        }

        @Override
        public void close() {
            // The shared session belongs to the Spring context.
        }
    }

    /**
     * Creates the node before reporting a concurrent create.
     */
    private final class RacingCreateClient extends DelegatingClient {
        private final ZookeeperClient racing;

        private RacingCreateClient(ZookeeperClient delegate, ZookeeperClient racing) {
            super(delegate);
            this.racing = racing;
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            racing.create(path, bytes("raced"), false);
            throw new KeeperException.NodeExistsException(path);
        }
    }

    /**
     * Creates the node as ephemeral before reporting a concurrent create.
     */
    private final class RacingEphemeralClient extends DelegatingClient {
        private boolean raced;

        private RacingEphemeralClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            if (!raced) {
                raced = true;
                super.create(path, bytes("raced"), true);
                throw new KeeperException.NodeExistsException(path);
            }
            super.create(path, data, ephemeral);
        }
    }

    /**
     * Reports a non-empty parent once, then delegates.
     */
    private final class NotEmptyClient extends CountingClient {
        private boolean failed;

        private NotEmptyClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void delete(String path) throws KeeperException, InterruptedException {
            if (!failed) {
                failed = true;
                throw new KeeperException.NotEmptyException(path);
            }
            super.delete(path);
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations)
                throws KeeperException, InterruptedException {
            if (!failed && !mutations.isEmpty()) {
                failed = true;
                throw new KeeperException.NotEmptyException(mutations.get(0).path().value());
            }
            super.applyMutations(mutations);
        }
    }

    /**
     * Counts syncs, batched reads, creates, updates and watch registrations.
     */
    private class CountingClient extends DelegatingClient {
        private final Set<String> readPaths = new LinkedHashSet<>();
        private int syncs;
        private int batches;
        private int partials;
        private int creates;
        private int updates;
        private int watches;

        private CountingClient(ZookeeperClient delegate) {
            super(delegate);
        }

        int getSyncs() {
            return syncs;
        }

        int getBatches() {
            return batches;
        }

        int getPartials() {
            return partials;
        }

        boolean wasRead(String path) {
            return readPaths.contains(path);
        }

        private int getCreates() {
            return creates;
        }

        int getUpdates() {
            return updates;
        }

        private int getWatches() {
            return watches;
        }

        @Override
        public void sync(String path) throws KeeperException, InterruptedException {
            syncs++;
            super.sync(path);
        }

        @Override
        public ZookeeperTreeLevel readLevel(List<String> paths) throws KeeperException, InterruptedException {
            batches++;
            return super.readLevel(paths);
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
                throws KeeperException, InterruptedException {
            partials++;
            readPaths.addAll(paths);
            return super.readNodes(paths);
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            creates++;
            super.create(path, data, ephemeral);
        }

        @Override
        public boolean setData(String path, byte[] data) throws KeeperException, InterruptedException {
            updates++;
            return super.setData(path, data);
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            watches++;
            super.addWatch(path, watcher);
        }
    }

    /**
     * Fails every create of one path, so a declaration cannot be applied.
     */
    private final class BrokenCreateClient extends CountingClient {
        private final String blocked;

        private BrokenCreateClient(ZookeeperClient delegate, String blocked) {
            super(delegate);
            this.blocked = blocked;
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            if (blocked.equals(path)) {
                throw new KeeperException.NoNodeException(path);
            }
            super.create(path, data, ephemeral);
        }
    }

    /**
     * Fails every delete of one path, so a clear cannot be completed.
     */
    private final class BrokenDeleteClient extends CountingClient {
        private final String blocked;

        private BrokenDeleteClient(ZookeeperClient delegate, String blocked) {
            super(delegate);
            this.blocked = blocked;
        }

        @Override
        public void delete(String path) throws KeeperException, InterruptedException {
            if (blocked.equals(path)) {
                throw new IllegalStateException("Delete failed");
            }
            super.delete(path);
        }
    }

    /**
     * Reports a new connection epoch, as a reconnect within the same session would.
     */
    private final class EpochClient extends DelegatingClient {
        private long epoch = 1L;
        private int watches;

        private EpochClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private void advance() {
            epoch++;
        }

        private int getWatches() {
            return watches;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            watches++;
            super.addWatch(path, watcher);
        }
    }

    /**
     * Advances the synthetic connection epoch during the first watch registration.
     */
    private final class RaceEpochClient extends DelegatingClient {
        private long epoch = 1L;
        private int watches;

        private RaceEpochClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private int getWatches() {
            return watches;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            watches++;
            if (watches == 1) {
                epoch++;
            }
            super.addWatch(path, watcher);
        }
    }

    /**
     * Reports a synthetic connection epoch while counting the regular requests.
     */
    private final class CountingEpochClient extends CountingClient {
        private long epoch = 1L;

        private CountingEpochClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private void advance() {
            epoch++;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }
    }

    /**
     * Rejects a watch registration, so the tracker must fall back to full reads.
     */
    private final class FailingWatchClient extends DelegatingClient {
        private FailingWatchClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException {
            throw KeeperException.create(KeeperException.Code.NOAUTH);
        }
    }

    /**
     * Suppresses the barrier update and uses a short connection timeout.
     */
    private final class NoBarrierClient extends DelegatingClient {
        private final int timeout;

        private NoBarrierClient(ZookeeperClient delegate, int timeout) {
            super(delegate);
            this.timeout = timeout;
        }

        @Override
        public boolean setData(String path, byte[] data) {
            // The barrier event is never produced.
            return false;
        }

        @Override
        public int getConnectionTimeoutMs() {
            return timeout;
        }
    }

    /**
     * Suppresses the barrier update until it is recovered, then delegates the update.
     */
    private final class RecoveringBarrierClient extends DelegatingClient {
        private final int timeout;
        private boolean failing = true;

        private RecoveringBarrierClient(ZookeeperClient delegate, int timeout) {
            super(delegate);
            this.timeout = timeout;
        }

        private void recover() {
            failing = false;
        }

        @Override
        public boolean setData(String path, byte[] data) throws KeeperException, InterruptedException {
            if (failing) {
                // The barrier event is never produced.
                return false;
            }
            return super.setData(path, data);
        }

        @Override
        public int getConnectionTimeoutMs() {
            return timeout;
        }
    }

    /**
     * Fails the barrier update.
     */
    private final class BrokenBarrierClient extends DelegatingClient {
        private BrokenBarrierClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public boolean setData(String path, byte[] data) {
            throw new IllegalStateException("Barrier write failed");
        }
    }

    /**
     * Fails the barrier update while counting the other operations.
     */
    private final class CountingBrokenBarrierClient extends CountingClient {
        private CountingBrokenBarrierClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public boolean setData(String path, byte[] data) {
            throw new IllegalStateException("Barrier write failed");
        }
    }

    /**
     * Drops watch events of one path, as a lost or coalesced event would.
     */
    private final class SuppressingWatchClient extends CountingClient {
        private final String suppressed;

        private SuppressingWatchClient(ZookeeperClient delegate, String suppressed) {
            super(delegate);
            this.suppressed = suppressed;
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            super.addWatch(path, event -> {
                if (!suppressed.equals(event.getPath())) {
                    watcher.process(event);
                }
            });
        }
    }

    /**
     * Fails the watch re-registration after the first successful registration.
     */
    private final class EpochFailingWatchClient extends DelegatingClient {
        private long epoch = 1L;
        private int watches;

        private EpochFailingWatchClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private void advance() {
            epoch++;
        }

        private int getWatches() {
            return watches;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }

        @Override
        public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
            watches++;
            if (watches > 1) {
                throw KeeperException.create(KeeperException.Code.NOAUTH);
            }
            super.addWatch(path, watcher);
        }
    }

    /**
     * Rejects reads outside the allowed paths.
     */
    private final class LimitedClient extends DelegatingClient {
        private final Set<String> allowed;

        private LimitedClient(ZookeeperClient delegate, Set<String> allowed) {
            super(delegate);
            this.allowed = allowed;
        }

        @Override
        public ZookeeperTreeLevel readLevel(List<String> paths) throws KeeperException, InterruptedException {
            check(paths);
            return super.readLevel(paths);
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths) throws KeeperException, InterruptedException {
            check(paths);
            return super.readNodes(paths);
        }

        private void check(List<String> paths) {
            for (String path : paths) {
                if (!allowed.contains(path)) {
                    throw new IllegalStateException("Unexpected tree read of '" + path + "'");
                }
            }
        }
    }

    /**
     * Rejects a single-node create, so the batched write path is the only working one.
     */
    private final class BatchOnlyClient extends DelegatingClient {
        private BatchOnlyClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral) {
            throw new IllegalStateException("Single-node create of '" + path + "' is not expected");
        }
    }

    /**
     * Fails the first batched write with a simulated concurrent change.
     */
    private final class FailingClient extends DelegatingClient {
        private int remainingFailures;
        private final boolean nodeExists;

        private FailingClient(ZookeeperClient delegate, int failures, boolean nodeExists) {
            super(delegate);
            this.remainingFailures = failures;
            this.nodeExists = nodeExists;
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations)
                throws KeeperException, InterruptedException {
            if (remainingFailures > 0 && !mutations.isEmpty()) {
                remainingFailures--;
                if (nodeExists) {
                    throw new KeeperException.NodeExistsException(mutations.get(0).path().value());
                }
                throw new KeeperException.NoNodeException(mutations.get(0).path().value());
            }
            super.applyMutations(mutations);
        }
    }

    /**
     * Commits the first batched write and then reports it as a concurrent create.
     */
    private final class CommittingFailingClient extends DelegatingClient {
        private boolean failed;

        private CommittingFailingClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations)
                throws KeeperException, InterruptedException {
            super.applyMutations(mutations);
            if (!failed && !mutations.isEmpty()) {
                failed = true;
                throw new KeeperException.NodeExistsException(mutations.get(0).path().value());
            }
        }
    }

    /**
     * Fails the first partial read with a connection loss.
     */
    private final class FailingReadClient extends DelegatingClient {
        private int remainingFailures = 1;

        private FailingReadClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
                throws KeeperException, InterruptedException {
            if (remainingFailures > 0) {
                remainingFailures--;
                throw new KeeperException.ConnectionLossException();
            }
            return super.readNodes(paths);
        }
    }

    /**
     * Reports one child as vanished on the first read of its level.
     */
    private final class VanishingClient extends DelegatingClient {
        private final String vanished;
        private boolean reported;

        private VanishingClient(ZookeeperClient delegate, String vanished) {
            super(delegate);
            this.vanished = vanished;
        }

        @Override
        public ZookeeperTreeLevel readLevel(List<String> paths)
                throws KeeperException, InterruptedException {
            if (!reported && paths.contains(vanished)) {
                reported = true;
                return new ZookeeperTreeLevel(Map.of());
            }
            return super.readLevel(paths);
        }
    }

    /**
     * Interrupts the barrier creation of a tracker.
     */
    private final class InterruptingStartClient extends DelegatingClient {

        private InterruptingStartClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws InterruptedException {
            throw new InterruptedException("start interrupted");
        }
    }

    /**
     * Interrupts a watch re-registration after a simulated session replacement.
     */
    private final class InterruptingReRegisterClient extends DelegatingClient {
        private long epoch = 1L;
        private int watches;

        private InterruptingReRegisterClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private void advance() {
            epoch++;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }

        @Override
        public void addWatch(String path, Watcher watcher)
                throws KeeperException, InterruptedException {
            watches++;
            if (watches > 1) {
                throw new InterruptedException("watch interrupted");
            }
            super.addWatch(path, watcher);
        }
    }

    /**
     * Changes the connection epoch on every watch registration.
     */
    private final class UnstableEpochClient extends DelegatingClient {
        private long epoch = 1L;
        private int watches;

        private UnstableEpochClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private int getWatches() {
            return watches;
        }

        @Override
        public long connectionEpoch() {
            return epoch;
        }

        @Override
        public void addWatch(String path, Watcher watcher)
                throws KeeperException, InterruptedException {
            watches++;
            epoch++;
            super.addWatch(path, watcher);
        }
    }

    /**
     * Captures the registered watcher so a malformed event can be delivered.
     */
    private final class CapturingWatchClient extends DelegatingClient {
        private Watcher watcher;

        private CapturingWatchClient(ZookeeperClient delegate) {
            super(delegate);
        }

        private void fire(WatchedEvent event) {
            watcher.process(event);
        }

        @Override
        public void addWatch(String path, Watcher watcher)
                throws KeeperException, InterruptedException {
            this.watcher = watcher;
            super.addWatch(path, watcher);
        }
    }

    /**
     * Reports a non-empty parent without the path of the failed node.
     */
    private final class PathlessNotEmptyClient extends CountingClient {

        private PathlessNotEmptyClient(ZookeeperClient delegate) {
            super(delegate);
        }

        @Override
        public void delete(String path) throws KeeperException {
            throw new KeeperException.NotEmptyException();
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations) throws KeeperException {
            throw new KeeperException.NotEmptyException();
        }
    }

    /**
     * Creates an ancestor concurrently, so the explicit creation reports an existing node once.
     */
    private final class AncestorNodeExistsClient extends DelegatingClient {
        private final String blocked;
        private boolean raced;

        private AncestorNodeExistsClient(ZookeeperClient delegate, String blocked) {
            super(delegate);
            this.blocked = blocked;
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral)
                throws KeeperException, InterruptedException {
            if (!raced && blocked.equals(path)) {
                raced = true;
                throw new KeeperException.NodeExistsException(path);
            }
            super.create(path, data, ephemeral);
        }
    }

    /**
     * Returns a fixed tree instead of reading the server.
     */
    private static final class StubReader extends ZookeeperTreeReader {
        private final ZookeeperTree tree;

        private StubReader(ZookeeperClient client, ZookeeperNodeSerde codec, ZookeeperScope scope,
                           ZookeeperTree tree) {
            super(client, codec, scope);
            this.tree = tree;
        }

        @Override
        public ZookeeperTree read() {
            return tree;
        }

        @Override
        public ZookeeperTree read(ZookeeperPathSet paths) {
            return tree;
        }

        @Override
        public ZookeeperTree readAfterDrain() {
            return tree;
        }

        @Override
        public ZookeeperTree readAfterDrain(ZookeeperPathSet paths) {
            return tree;
        }
    }

    /**
     * Hides one path from the partial read result, as a stale read would.
     */
    private final class HidingClient extends DelegatingClient {
        private final String hidden;

        private HidingClient(ZookeeperClient delegate, String hidden) {
            super(delegate);
            this.hidden = hidden;
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
                throws KeeperException, InterruptedException {
            Map<ZookeeperPath, ZookeeperRawNode> result = new LinkedHashMap<>(super.readNodes(paths));
            result.remove(new ZookeeperPath(hidden));
            return result;
        }
    }
}
