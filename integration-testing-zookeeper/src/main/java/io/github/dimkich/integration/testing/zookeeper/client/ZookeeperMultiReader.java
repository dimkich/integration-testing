package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeMap;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import lombok.RequiredArgsConstructor;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Op;
import org.apache.zookeeper.OpResult;
import org.apache.zookeeper.data.Stat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;

/**
 * Sends read-only multi requests and decodes their results.
 * <p>
 * A missing node is reported for its own operation, so one vanished path does not fail the whole
 * batch. A request that the server rejects as too large is split in half and retried.
 */
@RequiredArgsConstructor
class ZookeeperMultiReader {

    private final String name;
    private final ZookeeperCallExecutor calls;
    private final ZookeeperBatchSettings batch;

    /**
     * Reads data and children of several nodes in one batched request.
     *
     * @param paths absolute znode paths
     * @return batched result
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperTreeLevel readLevel(List<ZookeeperPath> paths) throws KeeperException, InterruptedException {
        return split(paths, this::readLevelChunk, ZookeeperTreeLevel::merge,
                batch.readLevelBatchPaths());
    }

    /**
     * Reads data of several nodes in one batched request.
     * <p>
     * Only successful reads are returned; a missing node is expected for a partial read and is
     * simply absent from the result.
     *
     * @param paths absolute znode paths
     * @return raw node data by path, missing paths are absent
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperNodeMap<ZookeeperRawNode> readNodes(List<ZookeeperPath> paths)
            throws KeeperException, InterruptedException {
        return split(paths, this::readNodesChunk, this::mergeNodes, batch.readBatchPaths());
    }

    private <T> T split(List<ZookeeperPath> paths, Chunk<T> chunk, BinaryOperator<T> merge,
                        int chunkSize) throws KeeperException, InterruptedException {
        if (paths.size() <= chunkSize) {
            return splitRejected(paths, chunk, merge);
        }
        T result = null;
        for (int from = 0; from < paths.size(); from += chunkSize) {
            List<ZookeeperPath> part = paths.subList(from,
                    Math.min(from + chunkSize, paths.size()));
            T partial = splitRejected(part, chunk, merge);
            result = result == null ? partial : merge.apply(result, partial);
        }
        return result;
    }

    private <T> T splitRejected(List<ZookeeperPath> paths, Chunk<T> chunk, BinaryOperator<T> merge)
            throws KeeperException, InterruptedException {
        try {
            return chunk.read(paths);
        } catch (KeeperException e) {
            if (paths.size() == 1 || !isRecoverableChunkFailure(e)) {
                throw e;
            }
            int middle = paths.size() / 2;
            return merge.apply(
                    splitRejected(paths.subList(0, middle), chunk, merge),
                    splitRejected(paths.subList(middle, paths.size()), chunk, merge));
        }
    }

    /**
     * Returns whether a failed batch may be retried as two smaller batches. A large response can
     * exceed the client packet limit and surface as a connection loss or request timeout, not only
     * as a server argument error.
     */
    private boolean isRecoverableChunkFailure(KeeperException failure) {
        KeeperException.Code code = failure.code();
        String codeName = code == null ? "" : code.name();
        return "BADARGUMENTS".equals(codeName)
                || "CONNECTIONLOSS".equals(codeName)
                || "REQUESTTIMEOUT".equals(codeName)
                || "OPERATIONTIMEOUT".equals(codeName);
    }

    private ZookeeperNodeMap<ZookeeperRawNode> mergeNodes(
            ZookeeperNodeMap<ZookeeperRawNode> first,
            ZookeeperNodeMap<ZookeeperRawNode> second) {
        return first.merge(second);
    }

    private ZookeeperTreeLevel readLevelChunk(List<ZookeeperPath> paths)
            throws KeeperException, InterruptedException {
        return calls.execute("read level " + paths.size(), zooKeeper -> {
            List<Op> ops = new ArrayList<>(paths.size() * 2);
            for (ZookeeperPath path : paths) {
                ops.add(Op.getData(path.value()));
                ops.add(Op.getChildren(path.value()));
            }
            List<OpResult> results = zooKeeper.multi(ops);
            checkResultCount(results, ops.size(), "read level");
            Map<ZookeeperPath, ZookeeperTreeLevel.Entry> entries = new LinkedHashMap<>();
            for (int i = 0; i < paths.size(); i++) {
                ZookeeperPath path = paths.get(i);
                ZookeeperRawNode node = dataOrNull(path, results.get(i * 2));
                ZookeeperPathSet children = childrenOrNull(path, results.get(i * 2 + 1));
                if (node == null && children == null) {
                    continue;
                }
                if (node == null || children == null) {
                    throw new ZookeeperClientException("Unexpected ZooKeeper multi read result for '"
                            + path + "' on connection '" + name + "'");
                }
                entries.put(path, new ZookeeperTreeLevel.Entry(node, children));
            }
            return new ZookeeperTreeLevel(entries);
        });
    }

    private ZookeeperNodeMap<ZookeeperRawNode> readNodesChunk(List<ZookeeperPath> paths)
            throws KeeperException, InterruptedException {
        return calls.execute("read nodes " + paths.size(), zooKeeper -> {
            List<Op> ops = new ArrayList<>(paths.size());
            for (ZookeeperPath path : paths) {
                ops.add(Op.getData(path.value()));
            }
            List<OpResult> results = zooKeeper.multi(ops);
            checkResultCount(results, ops.size(), "read nodes");
            Map<ZookeeperPath, ZookeeperRawNode> data = new LinkedHashMap<>();
            for (int i = 0; i < paths.size(); i++) {
                ZookeeperPath path = paths.get(i);
                ZookeeperRawNode node = dataOrNull(path, results.get(i));
                if (node != null) {
                    data.put(path, node);
                }
            }
            return new ZookeeperNodeMap<>(data);
        });
    }

    private ZookeeperRawNode dataOrNull(ZookeeperPath path, OpResult result)
            throws KeeperException {
        if (result instanceof OpResult.GetDataResult getData) {
            return toNode(getData);
        }
        checkMissing(path, result);
        return null;
    }

    private ZookeeperPathSet childrenOrNull(ZookeeperPath path, OpResult result)
            throws KeeperException {
        if (result instanceof OpResult.GetChildrenResult getChildren) {
            List<String> names = getChildren.getChildren();
            return childPaths(path, names == null ? List.of() : names);
        }
        checkMissing(path, result);
        return null;
    }

    private ZookeeperPathSet childPaths(ZookeeperPath parent, List<String> names) {
        List<ZookeeperPath> paths = new ArrayList<>(names.size());
        for (String name : names) {
            paths.add(parent.child(name));
        }
        return new ZookeeperPathSet(paths);
    }

    /**
     * Accepts a missing node and rejects every other failed or unexpected operation.
     */
    private void checkMissing(ZookeeperPath path, OpResult result) throws KeeperException {
        if (result instanceof OpResult.ErrorResult error) {
            if (error.getErr() == KeeperException.Code.NONODE.intValue()) {
                return;
            }
            throw KeeperException.create(KeeperException.Code.get(error.getErr()), path.value());
        }
        throw new ZookeeperClientException("Unexpected ZooKeeper multi read result for '" + path
                + "' on connection '" + name + "'");
    }

    private ZookeeperRawNode toNode(OpResult.GetDataResult result) {
        Stat stat = result.getStat();
        return new ZookeeperRawNode(result.getData(), stat != null && stat.getEphemeralOwner() != 0L);
    }

    private void checkResultCount(List<OpResult> results, int expected, String operation) {
        if (results.size() != expected) {
            throw new ZookeeperClientException("ZooKeeper " + operation + " returned " + results.size()
                    + " results for " + expected + " operations on connection '" + name + "'");
        }
    }

    /**
     * One batched read that can reject a request that is too large.
     *
     * @param <T> result type
     */
    @FunctionalInterface
    private interface Chunk<T> {

        T read(List<ZookeeperPath> paths) throws KeeperException, InterruptedException;
    }
}
