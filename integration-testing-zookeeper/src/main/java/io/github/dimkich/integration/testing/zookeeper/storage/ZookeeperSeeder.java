package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyRequest;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyResult;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperCoverage;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperDeclaration;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlanner;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReadMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTree;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeSource;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;

import java.util.List;
import java.util.Map;

/**
 * Reconciles the managed subtree with a {@code KeyValueStorageInit} declaration.
 * <p>
 * A full apply makes the declaration authoritative: declared nodes are created or updated,
 * implicit parents are created as persistent parent nodes, and nodes absent from the declaration
 * are deleted bottom-up. An additive apply, used by test parts, only creates or updates the
 * declared entries and never deletes anything.
 * <p>
 * The seeder compares the declared state with a snapshot of the server, so a repeated declaration
 * writes only the nodes whose data or mode actually changed. It sends a batch of changes as one
 * transaction; when the server reports a concurrent change, it reads the tree again and rebuilds
 * the plan. A declared node with {@code null} data means a znode without data; an empty string
 * means empty data.
 * <p>
 * A successful apply returns the snapshot produced by the executed plan, so the caller can take
 * the next baseline without reading the server again. An additive apply folds a non-empty plan into
 * the known state and returns the complete result as well; an empty retry plan returns the fresh
 * read instead, so a committed but failed batch cannot be hidden. The result also lists the
 * mutations actually sent, so the caller can credit their watch events and avoid a redundant read.
 * <p>
 * An ignored subtree is preserved and is never read or deleted. A managed ancestor of an ignored
 * subtree therefore cannot be deleted: a clear or a full apply that would remove it fails with an
 * explanatory state error instead of a bare ZooKeeper {@code NotEmptyException}. Missing ancestors
 * of a configured managed root are created as persistent parents when the root itself is created.
 */
@Slf4j
public class ZookeeperSeeder {

    private final int applyAttempts = 3;

    private final ZookeeperPathClient client;
    private final ZookeeperTreeSource trees;
    private final ZookeeperNodeSerde codec;
    private final ZookeeperScope scope;
    private final ZookeeperMutationExecutor executor;
    private final ZookeeperPlanner planner = new ZookeeperPlanner();

    /**
     * Creates a seeder from the textual ZooKeeper adapter.
     *
     * @param client textual client used by the framework
     * @param trees  managed tree source
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     */
    public ZookeeperSeeder(ZookeeperClient client, ZookeeperTreeSource trees,
                           ZookeeperNodeSerde codec, ZookeeperScope scope) {
        this(new ZookeeperPathClientAdapter(client), trees, codec, scope);
    }

    /**
     * Creates a seeder.
     *
     * @param client domain-facing client
     * @param trees  managed tree source
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     */
    public ZookeeperSeeder(ZookeeperPathClient client, ZookeeperTreeSource trees,
                           ZookeeperNodeSerde codec, ZookeeperScope scope) {
        this.client = client;
        this.trees = trees;
        this.codec = codec;
        this.scope = scope;
        this.executor = new ZookeeperMutationExecutor(client);
    }

    /**
     * Applies a declaration to the managed subtree.
     *
     * @param declared complete declared state; at a container or case boundary
     * @param changed  entries new or changed since the previous declaration
     * @param mode     whether the declaration is authoritative
     * @return whether anything was written and the resulting snapshot
     * @throws Exception when ZooKeeper reports a failure
     */
    @SuppressWarnings("UnusedReturnValue")
    public ZookeeperApplyResult apply(Map<Object, Object> declared, Map<Object, Object> changed,
                                      ZookeeperApplyMode mode) throws Exception {
        return apply(declared, changed, mode, null);
    }

    /**
     * Applies a declaration to the managed subtree using an already known current state.
     * <p>
     * When the caller can prove that the state is still current, it is used instead of reading the
     * server. The snapshot must be complete for a full apply; for an additive apply the caller may
     * pass the complete snapshot it already knows, so the resulting state can be computed without
     * a read.
     *
     * @param declared      complete declared state; at a container or case boundary
     * @param changed       entries new or changed since the previous declaration
     * @param mode          whether the declaration is authoritative
     * @param knownSnapshot complete snapshot that is still current, or {@code null} to read it
     * @return whether anything was written and the resulting snapshot
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperApplyResult apply(Map<Object, Object> declared, Map<Object, Object> changed,
                                      ZookeeperApplyMode mode, ZookeeperSnapshot knownSnapshot)
            throws Exception {
        if (mode == null) {
            throw new IllegalArgumentException("An apply requires an apply mode");
        }
        ZookeeperDeclaration declaration = new ZookeeperDeclaration(declared, scope);
        ZookeeperDeclaration changedDeclaration = mode.removesUnexpected()
                ? declaration : new ZookeeperDeclaration(changed, scope);
        ZookeeperApplyRequest request = new ZookeeperApplyRequest(declaration,
                changedDeclaration, mode);
        if (!request.isAuthoritative() && request.nodesToApply().isEmpty()) {
            return new ZookeeperApplyResult(false, knownSnapshot, new ZookeeperPlan(List.of()));
        }
        KeeperException lastFailure = null;
        boolean applied = false;
        for (int attempt = 0; attempt < applyAttempts; attempt++) {
            ZookeeperSnapshot current = attempt == 0 && knownSnapshot != null
                    ? knownSnapshot : readCurrent(request);
            ensureRootAncestors(current);
            ZookeeperSnapshot resultBase = resultBase(current, knownSnapshot, request);
            ZookeeperPlan plan = planner.reconcile(current, request, codec);
            if (plan.isEmpty()) {
                // The plan was built against the fresh state. Returning an older known snapshot
                // here would hide the writes of a failed batch that was actually applied, so the
                // empty plan keeps its own base even when it is a partial retry read.
                return new ZookeeperApplyResult(applied, current.applied(plan, codec),
                        new ZookeeperPlan(List.of()));
            }
            try {
                // The exact outcome of a failed batch is unknown: a previous chunk may already be
                // applied, so the state counts as changed even when the rebuilt plan is empty.
                applied = true;
                executor.apply(plan);
            } catch (KeeperException.NodeExistsException | KeeperException.NoNodeException
                     | KeeperException.NotEmptyException
                     | KeeperException.NoChildrenForEphemeralsException e) {
                if (e instanceof KeeperException.NotEmptyException notEmpty
                        && hasProtectedChildren(plan, notEmpty)) {
                    throw protectedChildrenFailure(notEmpty);
                }
                lastFailure = e;
                log.debug("ZooKeeper tree changed before the declaration was applied, retrying: {}",
                        e.getMessage());
                continue;
            }
            log.debug("ZooKeeper storage '{}' applied: declared={}, written={}, mode={}",
                    client.getName(), declaration.getNodes().size(),
                    request.nodesToApply().getNodes().size(), mode);
            return new ZookeeperApplyResult(true, resultBase.applied(plan, codec), plan);
        }
        throw lastFailure;
    }

    private ZookeeperSnapshot readCurrent(ZookeeperApplyRequest request) throws Exception {
        ZookeeperTree tree = trees.read(request.readCoverage(), ZookeeperReadMode.SYNCED);
        return new ZookeeperSnapshot(tree, codec);
    }

    /**
     * Selects the state that the resulting snapshot is derived from.
     * <p>
     * A full apply always reads a complete tree. An additive apply is planned from a partial tree
     * on a retry, but the result of a non-empty plan must be merged into the complete snapshot that
     * the caller already knows; otherwise the incomplete plan base would be returned as a complete
     * baseline. An empty plan is returned as the fresh state it was built against instead, because
     * a failed batch may already be applied and the older known snapshot would hide the committed
     * changes.
     *
     * @param current       snapshot used to build the plan
     * @param knownSnapshot complete snapshot supplied by the caller, may be {@code null}
     * @param request       current apply request
     * @return complete result base when one is available
     */
    private ZookeeperSnapshot resultBase(ZookeeperSnapshot current, ZookeeperSnapshot knownSnapshot,
                                         ZookeeperApplyRequest request) {
        if (request.isAuthoritative()) {
            return current;
        }
        return knownSnapshot != null && knownSnapshot.isComplete() ? knownSnapshot : current;
    }

    /**
     * Creates missing znodes above a configured managed root so that the root itself can be
     * created. A direct child of the server root has no ancestors and costs no requests.
     *
     * @param current current snapshot
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    private void ensureRootAncestors(ZookeeperSnapshot current)
            throws KeeperException, InterruptedException {
        if (!current.isAbsent() || current.isServerRoot()) {
            return;
        }
        for (ZookeeperPath ancestor : current.rootPath().ancestors()) {
            if (client.exists(ancestor)) {
                continue;
            }
            try {
                client.create(ancestor, null, false);
            } catch (KeeperException.NodeExistsException ignored) {
                // Another writer created the same ancestor concurrently.
            }
        }
    }

    /**
     * Detects an ignored or reserved child that makes a planned delete impossible. A concurrent
     * managed child is retryable; an ignored subtree is not, because the framework must preserve
     * it. Without this check the caller would receive a bare {@code NotEmptyException} after the
     * retry budget.
     *
     * @param plan failed plan
     * @return {@code true} when at least one delete is blocked by a protected child
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    private boolean hasProtectedChildren(ZookeeperPlan plan, KeeperException.NotEmptyException failure)
            throws KeeperException, InterruptedException {
        String failedPath = failure.getPath();
        if (failedPath != null) {
            return hasProtectedChildren(new ZookeeperPath(failedPath));
        }
        for (ZookeeperMutation mutation : plan.mutations()) {
            if (mutation.kind() == ZookeeperMutation.Kind.DELETE
                    && hasProtectedChildren(mutation.path())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasProtectedChildren(ZookeeperPath path)
            throws KeeperException, InterruptedException {
        for (String child : client.getChildren(path)) {
            if (!scope.isManaged(path.child(child))) {
                return true;
            }
        }
        return false;
    }

    private IllegalStateException protectedChildrenFailure(KeeperException.NotEmptyException failure) {
        String path = failure.getPath() == null ? "a managed node" : "'" + failure.getPath() + "'";
        return new IllegalStateException("Cannot delete ZooKeeper node " + path
                + ": it contains an ignored or reserved subtree. Configure the ignored schema "
                + "outside the managed root or remove the subtree explicitly", failure);
    }

    /**
     * Removes every managed node below the configured root. The root itself is kept.
     *
     * @return {@code true} when at least one node was removed
     * @throws Exception when ZooKeeper reports a failure
     */
    @SuppressWarnings("UnusedReturnValue")
    public boolean clearAll() throws Exception {
        return clearAll(null).applied();
    }

    /**
     * Removes every managed node below the configured root using an already known current state.
     *
     * @param knownSnapshot complete snapshot that is still current, or {@code null} to read it
     * @return whether at least one node was removed, the resulting snapshot and the executed
     *         delete mutations
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperApplyResult clearAll(ZookeeperSnapshot knownSnapshot) throws Exception {
        KeeperException lastFailure = null;
        boolean applied = false;
        for (int attempt = 0; attempt < applyAttempts; attempt++) {
            ZookeeperSnapshot current = attempt == 0 && knownSnapshot != null
                    ? knownSnapshot : new ZookeeperSnapshot(
                            trees.read(new ZookeeperCoverage.Complete(), ZookeeperReadMode.SYNCED),
                            codec);
            ZookeeperPlan plan = planner.clear(current);
            if (plan.isEmpty()) {
                return new ZookeeperApplyResult(applied, current, new ZookeeperPlan(List.of()));
            }
            try {
                // A previous batch may already be applied when the current attempt fails.
                applied = true;
                executor.deleteAll(plan);
                // A successful batch removed every planned node; a node created concurrently
                // after it is an external change and is picked up by the watch.
                return new ZookeeperApplyResult(true, current.applied(plan, codec), plan);
            } catch (KeeperException.NoNodeException | KeeperException.NotEmptyException e) {
                if (e instanceof KeeperException.NotEmptyException notEmpty
                        && hasProtectedChildren(plan, notEmpty)) {
                    throw protectedChildrenFailure(notEmpty);
                }
                lastFailure = e;
                log.debug("ZooKeeper tree changed during clear, retrying: {}", e.getMessage());
            }
        }
        throw lastFailure;
    }
}
