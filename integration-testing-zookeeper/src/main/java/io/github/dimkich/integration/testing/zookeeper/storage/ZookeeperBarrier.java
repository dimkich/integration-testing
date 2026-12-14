package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.WatchedEvent;
import org.apache.zookeeper.Watcher;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Barrier write that drains the asynchronous watch callback queue.
 * <p>
 * A plain {@code sync} is not a deterministic drain: its response may be processed before an
 * earlier watch callback. The barrier write is queued after all earlier events, so waiting for
 * its own watch event guarantees that every earlier callback has already run. A missing barrier
 * is recreated; a timeout disables the tracker, while a transient write failure leaves it enabled
 * for the next check.
 */
@Slf4j
class ZookeeperBarrier {

    /**
     * Outcome of a barrier write.
     */
    enum Outcome {
        /** The barrier event was received; earlier callbacks have run. */
        DRAINED,
        /** The write or the wait failed transiently; the tracker may retry. */
        FAILED,
        /** The wait timed out; the tracker is no longer reliable. */
        TIMED_OUT
    }

    private final ZookeeperPathClient client;
    private final ZookeeperPath path;
    private final ZookeeperPath parent;

    private volatile CountDownLatch latch;
    private long sequence;

    /**
     * Creates a barrier at the given framework path from the textual client adapter.
     *
     * @param client textual client used by the framework
     * @param path   barrier znode path
     */
    ZookeeperBarrier(ZookeeperClient client, ZookeeperPath path) {
        this(new ZookeeperPathClientAdapter(client), path);
    }

    /**
     * Creates a barrier at the given framework path.
     *
     * @param client domain-facing client
     * @param path   barrier znode path
     */
    ZookeeperBarrier(ZookeeperPathClient client, ZookeeperPath path) {
        this.client = client;
        this.path = path;
        this.parent = path.parent();
    }

    /**
     * Creates the barrier znode and its framework parent when needed. The method is idempotent.
     *
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void ensure() throws KeeperException, InterruptedException {
        // The barrier is created first: a warm connection already has the framework subtree, so
        // one request is enough instead of an always failing parent create. A cold connection
        // creates the parent and retries the barrier.
        try {
            client.create(path, null, false);
            return;
        } catch (KeeperException.NoNodeException e) {
            // The framework subtree does not exist yet.
        } catch (KeeperException.NodeExistsException ignored) {
            return;
        }
        try {
            client.create(parent, null, false);
        } catch (KeeperException.NodeExistsException ignored) {
            // Another tracker or a previous run already created the framework subtree.
        }
        try {
            client.create(path, null, false);
        } catch (KeeperException.NodeExistsException ignored) {
            // The barrier already exists.
        }
    }

    /**
     * Writes the barrier and waits for its watch event.
     *
     * @return barrier outcome
     */
    Outcome await() {
        CountDownLatch currentLatch = new CountDownLatch(1);
        latch = currentLatch;
        try {
            try {
                client.setData(path, barrierData());
            } catch (KeeperException.NoNodeException e) {
                ensure();
                client.setData(path, barrierData());
            }
            if (!currentLatch.await(client.getConnectionTimeoutMs(), TimeUnit.MILLISECONDS)) {
                log.info("ZooKeeper change tracker barrier timed out on connection '{}'",
                        client.getName());
                return Outcome.TIMED_OUT;
            }
            return Outcome.DRAINED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Outcome.FAILED;
        } catch (Exception e) {
            log.debug("ZooKeeper change tracker barrier failed on connection '{}': {}",
                    client.getName(), e.getMessage());
            return Outcome.FAILED;
        } finally {
            latch = null;
        }
    }

    /**
     * Signals the barrier when the event belongs to its znode.
     * <p>
     * Only a data change may release the latch. A create event can be produced by
     * {@link #ensure()} when the barrier is recreated, and a delete event by {@link #close()};
     * treating either as a successful barrier would release the wait before the actual barrier
     * write.
     *
     * @param event event reported by the watch
     * @return {@code true} when the event was the barrier event
     */
    boolean signal(WatchedEvent event) {
        if (event.getType() != Watcher.Event.EventType.NodeDataChanged
                || !path.value().equals(event.getPath())) {
            return false;
        }
        CountDownLatch currentLatch = latch;
        if (currentLatch != null) {
            currentLatch.countDown();
        }
        return true;
    }

    /**
     * Removes the barrier znode. A missing znode, a closed session or a disconnected client is
     * ignored. A disconnected client is not asked to open a new session just for this cleanup;
     * shutdown must stay fast and must not wait for a connection timeout.
     */
    void close() {
        if (!client.isConnected()) {
            // Do not open a new session just to remove a technical node during shutdown.
            log.debug("ZooKeeper barrier is not deleted because connection '{}' is not connected",
                    client.getName());
            return;
        }
        boolean interrupted = Thread.interrupted();
        try {
            client.delete(path);
        } catch (InterruptedException e) {
            interrupted = true;
            log.debug("Interrupted while deleting the ZooKeeper barrier");
        } catch (Exception ignored) {
            // The session may already be closed or the barrier may be gone.
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private byte[] barrierData() {
        return Long.toString(++sequence).getBytes(StandardCharsets.UTF_8);
    }
}
