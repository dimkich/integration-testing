package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;

import java.util.List;
import java.util.Map;

/**
 * Operations of one framework ZooKeeper connection.
 * <p>
 * The module opens its own session and does not use the client of the application under test.
 * Read and write operations are retried by the implementation, because the ZooKeeper client
 * reports a connection loss for operations that were in flight. The interface is the boundary of
 * the storage layer, so a test can replace the connection with a decorator without inheriting the
 * implementation and without opening an unused session.
 * <p>
 * The interface keeps textual path arguments because it is the ZooKeeper adapter boundary that
 * tests stub and observe; the domain model above it uses {@link ZookeeperPath}. Read results are
 * already keyed by domain paths so the storage does not convert them back.
 * <p>
 * The client is thread-safe and is closed when the Spring context is shut down.
 */
public interface ZookeeperClient extends AutoCloseable {

    /**
     * Returns the logical connection name.
     *
     * @return connection name used in logs and error messages
     */
    String getName();

    /**
     * Returns the connection timeout of the session.
     *
     * @return connection timeout in milliseconds
     */
    int getConnectionTimeoutMs();

    /**
     * Sends a sync request and waits until the connected server has caught up with the leader.
     * A missing path is treated as already synchronized.
     *
     * @param path path to synchronize
     * @throws KeeperException      when ZooKeeper reports a failure other than a missing node
     * @throws InterruptedException when the thread is interrupted
     */
    void sync(String path) throws KeeperException, InterruptedException;

    /**
     * Registers a persistent recursive watch on the given path. The watch is kept by the server
     * for the whole session and is re-registered by the client after a connection loss.
     *
     * @param path    absolute znode path
     * @param watcher event listener
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException;

    /**
     * Returns the connection epoch. The value changes when the session is opened, replaced or
     * closed, and on every reconnect within the same session. Watch registrations are lost on a
     * session change and events may be missed during a reconnect, so a caller can use the epoch to
     * force a full read.
     *
     * @return current connection epoch
     */
    long connectionEpoch();

    /**
     * Returns whether the session currently has a live connection to a server.
     * <p>
     * The method is used by best-effort shutdown code: a framework znode must not be deleted when
     * the client would have to open a new session and wait for a connection first.
     *
     * @return {@code true} when the session is connected to a ZooKeeper server
     */
    default boolean isConnected() {
        return true;
    }

    /**
     * Reads a node.
     *
     * @param path absolute znode path
     * @return node data and mode, or {@code null} when the node does not exist
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperRawNode getData(String path) throws KeeperException, InterruptedException;

    /**
     * Returns the children of a node.
     *
     * @param path absolute znode path
     * @return child names, empty when the node does not exist
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    List<String> getChildren(String path) throws KeeperException, InterruptedException;

    /**
     * Reads data and children of several nodes in one batched request.
     * <p>
     * The operations are sent as a read-only {@code multi}, so a missing node is reported for its
     * own operation instead of failing the whole batch. The request is split in half when the
     * server rejects it as too large.
     *
     * @param paths absolute znode paths
     * @return batched result keyed by domain paths
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperTreeLevel readLevel(List<String> paths) throws KeeperException, InterruptedException;

    /**
     * Reads data of several nodes in one batched request.
     * <p>
     * Only successful reads are returned; a missing node is expected for a partial read and is
     * simply absent from the result. The request is split in half when the server rejects it as
     * too large.
     *
     * @param paths absolute znode paths
     * @return raw node data by path, missing paths are absent
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
            throws KeeperException, InterruptedException;

    /**
     * Checks whether a node exists.
     *
     * @param path absolute znode path
     * @return {@code true} when the node exists
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    boolean exists(String path) throws KeeperException, InterruptedException;

    /**
     * Creates a node with an open ACL.
     *
     * @param path      absolute znode path
     * @param data      raw data, may be {@code null}
     * @param ephemeral whether the node is ephemeral
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void create(String path, byte[] data, boolean ephemeral) throws KeeperException, InterruptedException;

    /**
     * Replaces node data.
     *
     * @param path absolute znode path
     * @param data raw data, may be {@code null}
     * @return whether the node is ephemeral after the update
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    boolean setData(String path, byte[] data) throws KeeperException, InterruptedException;

    /**
     * Deletes a node.
     *
     * @param path absolute znode path
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void delete(String path) throws KeeperException, InterruptedException;

    /**
     * Applies planned changes in batched write transactions.
     * <p>
     * The mutations keep their order: deletes go bottom-up, creates and updates go top-down.
     * A batch is atomic, so a conflict reported by the server (a node created or removed
     * concurrently) rolls the batch back and lets the caller re-read the tree and rebuild the
     * plan. Batches are limited by the operation count and the payload size.
     *
     * @param mutations ordered changes
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void applyMutations(List<ZookeeperMutation> mutations) throws KeeperException, InterruptedException;

    /**
     * Closes the session. The method is idempotent and terminal: a later operation fails instead
     * of opening a new session.
     */
    @Override
    void close();
}
