package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Op;
import org.apache.zookeeper.OpResult;
import org.apache.zookeeper.data.Stat;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies planned changes in batched write transactions.
 * <p>
 * The mutations keep their order: deletes go bottom-up, creates and updates go top-down. A batch
 * is atomic, so a conflict reported by the server rolls the batch back and lets the caller re-read
 * the tree and rebuild the plan.
 */
class ZookeeperMultiWriter {

    private final ZookeeperCallExecutor calls;
    private final ZookeeperMutationBatcher batcher;

    ZookeeperMultiWriter(ZookeeperCallExecutor calls) {
        this(calls, new ZookeeperBatchSettings());
    }

    ZookeeperMultiWriter(ZookeeperCallExecutor calls, ZookeeperBatchSettings batch) {
        this.calls = calls;
        this.batcher = new ZookeeperMutationBatcher(batch);
    }

    /**
     * Applies ordered changes in one or more multi requests.
     *
     * @param plan ordered plan
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void apply(ZookeeperPlan plan) throws KeeperException, InterruptedException {
        for (List<ZookeeperMutation> batch : batcher.split(plan.mutations())) {
            calls.execute("apply " + batch.size(), zooKeeper -> {
                List<Op> ops = new ArrayList<>(batch.size());
                for (ZookeeperMutation mutation : batch) {
                    ops.add(batcher.toOp(mutation));
                }
                List<OpResult> results = zooKeeper.multi(ops);
                if (results == null || results.size() != ops.size()) {
                    throw new ZookeeperClientException("ZooKeeper apply returned an unexpected "
                            + "result count for " + ops.size() + " operations");
                }
                checkUpdatedModes(batch, results);
                return null;
            });
        }
    }

    /**
     * Verifies that an update did not race with a recreation in another mode. The stat of a
     * {@code SetDataResult} is returned by the same transaction, so this check costs no extra
     * request.
     *
     * @param batch   mutations of the transaction
     * @param results operation results
     * @throws KeeperException.NodeExistsException when an updated node has another mode
     */
    private void checkUpdatedModes(List<ZookeeperMutation> batch, List<OpResult> results)
            throws KeeperException.NodeExistsException {
        for (int i = 0; i < batch.size(); i++) {
            ZookeeperMutation mutation = batch.get(i);
            if (!(mutation instanceof ZookeeperMutation.Update update)) {
                continue;
            }
            if (!(results.get(i) instanceof OpResult.SetDataResult result)) {
                throw new ZookeeperClientException("Unexpected ZooKeeper setData result for '"
                        + update.path() + "'");
            }
            Stat stat = result.getStat();
            boolean ephemeral = stat != null && stat.getEphemeralOwner() != 0L;
            if (ephemeral != update.ephemeral()) {
                throw new KeeperException.NodeExistsException(update.path().value());
            }
        }
    }
}
