package io.github.dimkich.integration.testing.zookeeper;

import io.github.dimkich.integration.testing.wait.completion.WaitCompletion;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClientException;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperChangeTracker;
import lombok.RequiredArgsConstructor;

/**
 * {@link WaitCompletion} implementation for one ZooKeeper connection.
 * <p>
 * It is the standard synchronization point of the module: the test lifecycle invokes it after
 * initialization and after the test action. {@link #start()} only opens an activity window and
 * never blocks. {@link #awaitAndCheckActivity()} pumps the change-tracker barrier, so every watch
 * callback that reached the session before the barrier has already been processed, and returns
 * whether new managed events were recorded since the previous step.
 * <p>
 * The changed paths are not consumed here. The storage still receives them from
 * {@link ZookeeperChangeTracker#check()} and reuses the barrier of the last step, so the diff does
 * not spend a second round trip.
 */
@RequiredArgsConstructor
public class ZookeeperWaitCompletion implements WaitCompletion {

    private final ZookeeperChangeTracker tracker;

    /**
     * Opens a new activity window. The method must not block.
     */
    @Override
    public void start() {
        tracker.startWaitWindow();
    }

    /**
     * Pumps the barrier and takes the activity accumulated since the previous step.
     *
     * @return {@code true} when managed watch events were recorded since the previous step
     * @throws ZookeeperClientException when tracking is enabled but the watch or the barrier is
     *                                  unavailable
     */
    @Override
    public boolean awaitAndCheckActivity() {
        return tracker.awaitAndCheckActivity();
    }
}
