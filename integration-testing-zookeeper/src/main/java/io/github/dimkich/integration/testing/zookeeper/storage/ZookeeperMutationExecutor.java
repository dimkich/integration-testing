package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;

import java.util.List;

/**
 * Executes planned mutations with idempotent fallbacks for concurrent changes.
 * <p>
 * A single operation is sent directly, while several operations go as one transaction. A creation
 * that races with another creator updates the explicit node instead of failing; a deletion that
 * races with another deleter is treated as already applied. A multi request is atomic, so any
 * other conflict is left to the coordinator to re-read the tree and rebuild the plan.
 */
@Slf4j
class ZookeeperMutationExecutor {

    private final ZookeeperPathClient client;

    ZookeeperMutationExecutor(ZookeeperClient client) {
        this(new ZookeeperPathClientAdapter(client));
    }

    ZookeeperMutationExecutor(ZookeeperPathClient client) {
        this.client = client;
    }

    /**
     * Applies create, update and delete mutations.
     *
     * @param plan ordered plan
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void apply(ZookeeperPlan plan) throws KeeperException, InterruptedException {
        if (plan.isSingle()) {
            applySequential(plan.mutations());
            return;
        }
        // A mode switch is a deletion followed by a creation of the same path. ZooKeeper applies
        // the operations of a multi in order, so such a plan is sent as one transaction too.
        client.applyMutations(plan);
    }

    /**
     * Applies a clear plan: one delete is sent directly, several deletes go as one transaction.
     *
     * @param plan ordered delete plan
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void deleteAll(ZookeeperPlan plan) throws KeeperException, InterruptedException {
        if (!plan.isDeleteOnly()) {
            throw new IllegalArgumentException("A clear plan must contain only deletes");
        }
        if (plan.isSingle()) {
            deleteIfExists(plan.mutations().get(0).path());
            return;
        }
        client.applyMutations(plan);
    }

    private void applySequential(List<ZookeeperMutation> mutations)
            throws KeeperException, InterruptedException {
        for (ZookeeperMutation mutation : mutations) {
            switch (mutation.kind()) {
                case DELETE -> deleteIfExists(mutation.path());
                case UPDATE -> update((ZookeeperMutation.Update) mutation);
                case CREATE -> create((ZookeeperMutation.Create) mutation);
            }
        }
    }

    private void update(ZookeeperMutation.Update mutation)
            throws KeeperException, InterruptedException {
        boolean ephemeral = client.setData(mutation.path(), mutation.data());
        if (ephemeral != mutation.ephemeral()) {
            // The node was deleted and recreated in another mode between the tree read and the
            // update. Replan so the seeder can replace it atomically.
            throw new KeeperException.NodeExistsException(mutation.path().value());
        }
    }

    private void create(ZookeeperMutation.Create mutation)
            throws KeeperException, InterruptedException {
        try {
            client.create(mutation.path(), mutation.data(), mutation.ephemeral());
        } catch (KeeperException.NodeExistsException e) {
            ZookeeperRawNode existing;
            try {
                existing = client.getData(mutation.path());
            } catch (KeeperException.NoNodeException vanished) {
                throw e;
            }
            if (existing == null) {
                throw e;
            }
            if (existing.ephemeral() != mutation.ephemeral()) {
                // A concurrent writer created the same path with another mode. Updating the data
                // would silently keep the wrong mode, so let the seeder rebuild the plan with an
                // atomic delete + create.
                throw e;
            }
            if (!mutation.explicit()) {
                return;
            }
            boolean actualEphemeral = client.setData(mutation.path(), mutation.data());
            if (actualEphemeral != mutation.ephemeral()) {
                throw new KeeperException.NodeExistsException(mutation.path().value());
            }
        }
    }

    private void deleteIfExists(ZookeeperPath path) throws KeeperException, InterruptedException {
        try {
            client.delete(path);
        } catch (KeeperException.NoNodeException e) {
            log.debug("ZooKeeper node '{}' was already deleted", path);
        }
    }
}
