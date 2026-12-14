package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperCoverage;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeVanishedException;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReadMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperSnapshot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTree;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeAssembly;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeSource;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads the managed subtree of one connection.
 * <p>
 * The complete tree is walked breadth-first by {@link ZookeeperTreeAssembly}: one batched read
 * request returns the data and the children of a whole level. A {@code sync} before the walk
 * ensures that the connected server has caught up with the leader. A change that happens between
 * two levels is detected as a vanished node and the whole walk is retried a bounded number of
 * times.
 * <p>
 * A subtree hidden by an ignored or reserved path schema is not walked at all, so it is invisible
 * both to the diff and to the seeder. A returned tree carries its coverage, so the snapshot can
 * merge a partial read or replace itself with a complete one without a separate path set.
 */
@Slf4j
public class ZookeeperTreeReader implements ZookeeperTreeSource {

    private final ZookeeperPathClient client;
    private final ZookeeperNodeSerde codec;
    private final ZookeeperScope scope;
    private final ZookeeperBatchSettings batch;

    /**
     * Creates a reader for one connection from the textual ZooKeeper adapter with the module
     * batching defaults.
     *
     * @param client textual client used by the framework
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     */
    public ZookeeperTreeReader(ZookeeperClient client, ZookeeperNodeSerde codec,
                               ZookeeperScope scope) {
        this(client, codec, scope, new ZookeeperBatchSettings());
    }

    /**
     * Creates a reader for one connection from the textual ZooKeeper adapter.
     *
     * @param client textual client used by the framework
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     * @param batch  batching limits of the connection
     */
    public ZookeeperTreeReader(ZookeeperClient client, ZookeeperNodeSerde codec,
                               ZookeeperScope scope, ZookeeperBatchSettings batch) {
        this(new ZookeeperPathClientAdapter(client), codec, scope, batch);
    }

    /**
     * Creates a reader for one connection with the module batching defaults.
     *
     * @param client domain-facing client
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     */
    public ZookeeperTreeReader(ZookeeperPathClient client, ZookeeperNodeSerde codec,
                               ZookeeperScope scope) {
        this(client, codec, scope, new ZookeeperBatchSettings());
    }

    /**
     * Creates a reader for one connection.
     *
     * @param client domain-facing client
     * @param codec  path-aware node serde
     * @param scope  managed area of the connection
     * @param batch  batching limits of the connection
     */
    public ZookeeperTreeReader(ZookeeperPathClient client, ZookeeperNodeSerde codec,
                               ZookeeperScope scope, ZookeeperBatchSettings batch) {
        this.client = client;
        this.codec = codec;
        this.scope = scope;
        this.batch = batch == null ? new ZookeeperBatchSettings() : batch;
    }

    /**
     * Returns the managed tree as a map of paths to logical nodes.
     *
     * @return sorted snapshot, empty when the managed root does not exist
     * @throws Exception when ZooKeeper reports a failure
     */
    public Map<String, Object> snapshot() throws Exception {
        return new ZookeeperSnapshot(read(), codec).asMap();
    }

    /**
     * Reads a managed tree with the given coverage and synchronization mode.
     *
     * @param coverage paths to read and whether the whole subtree is covered
     * @param mode     synchronization mode of the read
     * @return read tree carrying the same coverage
     * @throws Exception when ZooKeeper reports a failure
     */
    @Override
    public ZookeeperTree read(ZookeeperCoverage coverage, ZookeeperReadMode mode) throws Exception {
        if (coverage == null || mode == null) {
            throw new IllegalArgumentException("A tree read requires a coverage and a mode");
        }
        if (coverage.isComplete()) {
            return mode == ZookeeperReadMode.SYNCED ? read() : readAfterDrain();
        }
        ZookeeperPathSet paths = coverage.paths();
        return mode == ZookeeperReadMode.SYNCED ? read(paths) : readAfterDrain(paths);
    }

    /**
     * Reads the complete managed subtree.
     *
     * @return sorted snapshot, empty when the managed root does not exist
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperTree read() throws Exception {
        return readSynced(this::walk);
    }

    /**
     * Reads the complete managed subtree without a sync request.
     * <p>
     * The caller must have completed a successful tracker barrier: its write guarantees that the
     * connected server has applied every earlier change. A connection loss or a node that vanished
     * during the walk falls back to the regular synchronized read.
     *
     * @return sorted snapshot of the managed tree
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperTree readAfterDrain() throws Exception {
        return readDrained(this::walk, this::read);
    }

    /**
     * Reads only the requested nodes. Missing nodes are absent from the result, because an
     * additive declaration expects new paths.
     *
     * @param paths absolute znode paths
     * @return partial tree with the requested paths and the root
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperTree read(ZookeeperPathSet paths) throws Exception {
        return readSynced(() -> readPartial(paths));
    }

    /**
     * Reads only the requested nodes without a sync request.
     * <p>
     * The caller must have completed a successful tracker barrier. A connection loss falls back
     * to the regular synchronized partial read.
     *
     * @param paths absolute znode paths
     * @return partial tree with the requested paths and the root
     * @throws Exception when ZooKeeper reports a failure
     */
    public ZookeeperTree readAfterDrain(ZookeeperPathSet paths) throws Exception {
        return readDrained(() -> readPartial(paths), () -> read(paths));
    }

    private ZookeeperTree walk() throws KeeperException, InterruptedException {
        ZookeeperTreeAssembly assembly = new ZookeeperTreeAssembly(scope);
        while (!assembly.isComplete()) {
            try {
                assembly.accept(readLevel(assembly.currentLevel()));
            } catch (ZookeeperNodeVanishedException e) {
                throw new KeeperException.NoNodeException(e.getPath().value());
            }
        }
        return assembly.tree();
    }

    private ZookeeperTreeLevel readLevel(List<ZookeeperPath> paths)
            throws KeeperException, InterruptedException {
        int readLevelBatchPaths = batch.readLevelBatchPaths();
        if (!paths.isEmpty() && paths.size() <= readLevelBatchPaths) {
            return client.readLevel(new ZookeeperPathSet(paths));
        }
        TreeMap<ZookeeperPath, ZookeeperTreeLevel.Entry> entries = new TreeMap<>();
        for (int from = 0; from < paths.size(); from += readLevelBatchPaths) {
            List<ZookeeperPath> batch = paths.subList(from,
                    Math.min(from + readLevelBatchPaths, paths.size()));
            entries.putAll(client.readLevel(new ZookeeperPathSet(batch)).entries());
        }
        return new ZookeeperTreeLevel(entries);
    }

    private ZookeeperTree readSynced(ReadCall call) throws Exception {
        KeeperException lastFailure = null;
        int walkAttempts = 3;
        for (int attempt = 0; attempt < walkAttempts; attempt++) {
            try {
                client.sync(scope.rootPath());
                return call.read();
            } catch (KeeperException.NoNodeException e) {
                lastFailure = e;
                log.debug("ZooKeeper tree changed during the read, retrying: {}", e.getMessage());
            } catch (KeeperException.ConnectionLossException e) {
                lastFailure = e;
                log.debug("ZooKeeper connection lost during the read, retrying", e);
            }
        }
        throw lastFailure;
    }

    private ZookeeperTree readDrained(ReadCall call, ReadCall fallback) throws Exception {
        try {
            return call.read();
        } catch (KeeperException.NoNodeException | KeeperException.ConnectionLossException e) {
            log.debug("ZooKeeper tree changed during the drained read, reading with sync: {}",
                    e.getMessage());
            return fallback.read();
        }
    }

    private ZookeeperTree readPartial(ZookeeperPathSet paths)
            throws KeeperException, InterruptedException {
        int readPartialBatchPaths = batch.readBatchPaths();
        ZookeeperPathSet requested = paths.with(scope.rootPath());
        List<ZookeeperPath> ordered = requested.asList();
        TreeMap<ZookeeperPath, ZookeeperRawNode> nodes = new TreeMap<>();
        for (int from = 0; from < ordered.size(); from += readPartialBatchPaths) {
            List<ZookeeperPath> batch = ordered.subList(from,
                    Math.min(from + readPartialBatchPaths, ordered.size()));
            nodes.putAll(client.readNodes(new ZookeeperPathSet(batch)));
        }
        ZookeeperRawNode rootNode = nodes.remove(scope.rootPath());
        return new ZookeeperTree(scope.root(), rootNode, nodes,
                new ZookeeperCoverage.Partial(requested));
    }

    /**
     * One tree read used by the retry and drain policies.
     */
    @FunctionalInterface
    private interface ReadCall {

        ZookeeperTree read() throws Exception;
    }
}
