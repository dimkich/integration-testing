package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeMap;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.OpResult;
import org.apache.zookeeper.ZooKeeper;
import org.apache.zookeeper.data.Stat;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Test probe of the batched request limits.
 * <p>
 * The probe calls the package-private splitter and multi reader directly with scripted clients,
 * so the limits and the too-large-request recovery are checked without sending an oversized
 * request to the server.
 */
public class ZookeeperBatchProbe {

    private final ZookeeperMutationBatcher batcher = new ZookeeperMutationBatcher();

    /**
     * Splits writes by the operation count and by the payload size.
     *
     * @return batch sizes of the operation, payload and empty scenarios
     */
    public String writeSplit() {
        int largeData = 300 * 1024;
        List<ZookeeperMutation> operations = new ArrayList<>();
        for (int i = 0; i < 513; i++) {
            operations.add(new ZookeeperMutation.Create(
                    new ZookeeperPath("/test/n" + i), null, false, false));
        }
        List<ZookeeperMutation> payload = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            payload.add(new ZookeeperMutation.Create(
                    new ZookeeperPath("/test/large" + i), new byte[largeData], false, false));
        }
        ZookeeperMutationBatcher configured = new ZookeeperMutationBatcher(
                new ZookeeperBatchSettings(0, 0, 2, 400 * 1024));
        List<ZookeeperMutation> configuredOperations = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            configuredOperations.add(new ZookeeperMutation.Create(
                    new ZookeeperPath("/test/configured" + i), null, false, false));
        }
        List<ZookeeperMutation> configuredPayload = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            configuredPayload.add(new ZookeeperMutation.Create(
                    new ZookeeperPath("/test/configured-large" + i), new byte[largeData],
                    false, false));
        }
        return "ops=" + sizes(batcher.split(operations))
                + ",bytes=" + sizes(batcher.split(payload))
                + ",empty=" + batcher.split(List.of()).size()
                + ",configuredOps=" + sizes(configured.split(configuredOperations))
                + ",configuredBytes=" + sizes(configured.split(configuredPayload));
    }

    /**
     * Splits reads rejected by the server and rethrows the rejection of a single path.
     *
     * @return chunk sizes and the single-path failure
     */
    public String readSplit() {
        ScriptedCalls calls = new ScriptedCalls();
        ZookeeperMultiReader reader = new ZookeeperMultiReader("probe", calls, new ZookeeperBatchSettings());
        List<ZookeeperPath> paths = List.of(new ZookeeperPath("/test/a"),
                new ZookeeperPath("/test/b"), new ZookeeperPath("/test/c"),
                new ZookeeperPath("/test/d"));
        try {
            reader.readLevel(paths);
            reader.readNodes(paths);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
        String single;
        ScriptedCalls rejecting = new ScriptedCalls();
        rejecting.rejectSingle = true;
        ZookeeperMultiReader rejectingReader = new ZookeeperMultiReader("probe", rejecting, new ZookeeperBatchSettings());
        try {
            rejectingReader.readLevel(List.of(new ZookeeperPath("/test/a")));
            single = "accepted";
        } catch (Exception e) {
            single = e.getClass().getSimpleName();
        }
        ScriptedCalls configuredCalls = new ScriptedCalls();
        configuredCalls.acceptAll = true;
        ZookeeperMultiReader configuredReader = new ZookeeperMultiReader("probe",
                configuredCalls, new ZookeeperBatchSettings(2, 3, 0, 0));
        try {
            configuredReader.readLevel(paths);
            configuredReader.readNodes(paths);
        } catch (Exception e) {
            return "configured=" + e.getClass().getSimpleName();
        }
        return "level=" + calls.levelSizes + ",nodes=" + calls.nodeSizes + ",single=" + single
                + ",configuredLevel=" + configuredCalls.levelSizes
                + ",configuredNodes=" + configuredCalls.nodeSizes;
    }

    /**
     * Splits reads that lose the connection on a large response, not only on a server argument
     * error.
     *
     * @return chunk sizes of the split requests
     */
    public String readConnectionLossSplit() {
        ScriptedCalls calls = new ScriptedCalls();
        calls.connectionLoss = true;
        ZookeeperMultiReader reader = new ZookeeperMultiReader("probe", calls, new ZookeeperBatchSettings());
        List<ZookeeperPath> paths = List.of(new ZookeeperPath("/test/a"),
                new ZookeeperPath("/test/b"), new ZookeeperPath("/test/c"),
                new ZookeeperPath("/test/d"));
        try {
            reader.readLevel(paths);
            reader.readNodes(paths);
            return "level=" + calls.levelSizes + ",nodes=" + calls.nodeSizes;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks the protocol guards of a read transaction response.
     *
     * @return outcomes for an error result, a wrong result type and a wrong result count
     */
    public String readProtocolGuards() {
        return "error=" + readNodesWith(List.of(new OpResult.ErrorResult(
                KeeperException.Code.BADARGUMENTS.intValue())))
                + ",type=" + readNodesWith(List.of(new OpResult.SetDataResult(new Stat())))
                + ",count=" + readNodesWith(List.of());
    }

    /**
     * Checks that a missing stat and a null children list are normalized.
     *
     * @return read data size, children size and the ephemeral flag
     */
    public String readNullParts() {
        String normalized = readLevelResult(List.of(
                new OpResult.GetDataResult(new byte[0], null),
                new OpResult.GetChildrenResult(null)));
        String inconsistent = readLevelResult(List.of(
                new OpResult.GetDataResult(new byte[0], null),
                new OpResult.ErrorResult(KeeperException.Code.NONODE.intValue())));
        String missingData = readLevelResult(List.of(
                new OpResult.ErrorResult(KeeperException.Code.NONODE.intValue()),
                new OpResult.GetChildrenResult(List.of("child"))));
        String absent = readLevelResult(List.of(
                new OpResult.ErrorResult(KeeperException.Code.NONODE.intValue()),
                new OpResult.ErrorResult(KeeperException.Code.NONODE.intValue())));
        return normalized + ",inconsistent=" + inconsistent
                + ",missingData=" + missingData + ",absent=" + absent;
    }

    private String readLevelResult(List<OpResult> results) {
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        try {
            Mockito.when(zooKeeper.multi(Mockito.any())).thenReturn(results);
        } catch (KeeperException e) {
            return e.getClass().getSimpleName();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
        ZookeeperCallExecutor calls = executor(zooKeeper);
        ZookeeperPath path = new ZookeeperPath("/test/null-parts");
        try {
            ZookeeperTreeLevel level = new ZookeeperMultiReader("probe", calls, new ZookeeperBatchSettings())
                    .readLevel(List.of(path));
            ZookeeperTreeLevel.Entry entry = level.get(path);
            if (entry == null) {
                return "absent";
            }
            return "data=" + level.entries().size()
                    + ",children=" + entry.children().size()
                    + ",ephemeral=" + entry.node().ephemeral();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private ZookeeperCallExecutor executor(ZooKeeper zooKeeper) {
        return new ZookeeperCallExecutor("probe", null) {
            @Override
            <T> T execute(String description, KeeperCall<T> call) throws KeeperException {
                try {
                    return call.execute(zooKeeper);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new KeeperException.ConnectionLossException();
                }
            }
        };
    }

    @SuppressWarnings("resource")
    private String readNodesWith(List<OpResult> results) {
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        try {
            Mockito.when(zooKeeper.multi(Mockito.any())).thenReturn(results);
        } catch (KeeperException e) {
            return e.getClass().getSimpleName();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
        ZookeeperCallExecutor calls = new ZookeeperCallExecutor("probe", null) {
            @Override
            <T> T execute(String description, KeeperCall<T> call) throws KeeperException {
                try {
                    return call.execute(zooKeeper);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new KeeperException.ConnectionLossException();
                }
            }
        };
        try {
            new ZookeeperMultiReader("probe", calls, new ZookeeperBatchSettings()).readNodes(
                    List.of(new ZookeeperPath("/test/protocol-guard")));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private String sizes(List<List<ZookeeperMutation>> batches) {
        List<String> sizes = new ArrayList<>();
        for (List<ZookeeperMutation> batch : batches) {
            sizes.add(String.valueOf(batch.size()));
        }
        return String.join("+", sizes);
    }

    /**
     * Call executor that rejects every multi request with more than one path.
     */
    private static final class ScriptedCalls extends ZookeeperCallExecutor {

        private final List<Integer> levelSizes = new ArrayList<>();
        private final List<Integer> nodeSizes = new ArrayList<>();
        private boolean rejectSingle;
        private boolean connectionLoss;
        private boolean acceptAll;

        private ScriptedCalls() {
            super("probe", null);
        }

        @Override
        @SuppressWarnings("unchecked")
        <T> T execute(String description, KeeperCall<T> call) throws KeeperException {
            int size = Integer.parseInt(description.substring(description.lastIndexOf(' ') + 1));
            if (description.startsWith("read level")) {
                if (rejectSingle) {
                    throw new KeeperException.BadArgumentsException("/split");
                }
                levelSizes.add(size);
                if (!acceptAll && size > 1) {
                    throw chunkFailure();
                }
                return (T) new ZookeeperTreeLevel(Map.of());
            }
            if (description.startsWith("read nodes")) {
                nodeSizes.add(size);
                if (!acceptAll && size > 1) {
                    throw chunkFailure();
                }
                return (T) new ZookeeperNodeMap<ZookeeperRawNode>();
            }
            throw new UnsupportedOperationException(description);
        }

        private KeeperException chunkFailure() {
            return connectionLoss
                    ? new KeeperException.ConnectionLossException()
                    : new KeeperException.BadArgumentsException("/split");
        }
    }
}
