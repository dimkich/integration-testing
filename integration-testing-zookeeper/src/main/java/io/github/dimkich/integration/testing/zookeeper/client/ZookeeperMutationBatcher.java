package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.Op;
import org.apache.zookeeper.ZooDefs;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits planned changes into server-sized write transactions and maps them to ZooKeeper
 * operations.
 * <p>
 * A multi request is rejected above the server operation limit, so a batch stays below the
 * configured operation and payload limits. The batcher is an instance collaborator of the multi
 * writer; it has no static state.
 */
class ZookeeperMutationBatcher {

    private final ZookeeperBatchSettings batch;

    ZookeeperMutationBatcher() {
        this(new ZookeeperBatchSettings());
    }

    ZookeeperMutationBatcher(ZookeeperBatchSettings batch) {
        this.batch = batch == null ? new ZookeeperBatchSettings() : batch;
    }

    /**
     * Splits mutations into ordered batches that fit one multi request.
     *
     * @param mutations ordered changes
     * @return ordered batches, empty when there is nothing to apply
     */
    List<List<ZookeeperMutation>> split(List<ZookeeperMutation> mutations) {
        int writeBatchOperations = batch.writeBatchOperations();
        int writeBatchBytes = batch.writeBatchBytes();
        List<List<ZookeeperMutation>> batches = new ArrayList<>();
        List<ZookeeperMutation> current = new ArrayList<>();
        int payload = 0;
        for (ZookeeperMutation mutation : mutations) {
            int size = payloadSize(mutation);
            if (!current.isEmpty()
                    && (current.size() >= writeBatchOperations
                    || payload + size > writeBatchBytes)) {
                batches.add(current);
                current = new ArrayList<>();
                payload = 0;
            }
            current.add(mutation);
            payload += size;
        }
        if (!current.isEmpty()) {
            batches.add(current);
        }
        return batches;
    }

    /**
     * Maps a planned change to a ZooKeeper transaction operation.
     *
     * @param mutation planned change
     * @return transaction operation
     */
    Op toOp(ZookeeperMutation mutation) {
        return switch (mutation.kind()) {
            case CREATE -> {
                ZookeeperMutation.Create create = (ZookeeperMutation.Create) mutation;
                yield Op.create(create.path().value(), create.data(),
                        ZooDefs.Ids.OPEN_ACL_UNSAFE,
                        create.ephemeral() ? CreateMode.EPHEMERAL : CreateMode.PERSISTENT);
            }
            case UPDATE -> {
                ZookeeperMutation.Update update = (ZookeeperMutation.Update) mutation;
                yield Op.setData(update.path().value(), update.data(), -1);
            }
            case DELETE -> Op.delete(mutation.path().value(), -1);
        };
    }

    private int payloadSize(ZookeeperMutation mutation) {
        int writeOperationOverhead = 256;
        if (mutation instanceof ZookeeperMutation.Create create) {
            return writeOperationOverhead + dataSize(create.data());
        }
        if (mutation instanceof ZookeeperMutation.Update update) {
            return writeOperationOverhead + dataSize(update.data());
        }
        return writeOperationOverhead;
    }

    private int dataSize(byte[] data) {
        return data == null ? 0 : data.length;
    }
}
