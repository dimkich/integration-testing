package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeMap;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;

import java.util.List;

/**
 * Domain-facing operations of one framework ZooKeeper connection.
 * <p>
 * The storage layer works with {@link ZookeeperPath} values only. The separate
 * {@link ZookeeperClient} interface is the textual adapter to the ZooKeeper API, so test stubs
 * keep their path arguments in the expected textual form while the domain stays object-based.
 */
public interface ZookeeperPathClient {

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
     *
     * @param path path to synchronize
     * @throws KeeperException      when ZooKeeper reports a failure other than a missing node
     * @throws InterruptedException when the thread is interrupted
     */
    void sync(ZookeeperPath path) throws KeeperException, InterruptedException;

    /**
     * Registers a persistent recursive watch on the given path.
     *
     * @param path    absolute znode path
     * @param watcher event listener
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void addWatch(ZookeeperPath path, Watcher watcher) throws KeeperException, InterruptedException;

    /**
     * Returns the connection epoch.
     *
     * @return current connection epoch
     */
    long connectionEpoch();

    /**
     * Returns whether the session currently has a live connection to a server.
     *
     * @return {@code true} when the session is connected to a ZooKeeper server
     */
    boolean isConnected();

    /**
     * Reads a node.
     *
     * @param path absolute znode path
     * @return node data and mode, or {@code null} when the node does not exist
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperRawNode getData(ZookeeperPath path) throws KeeperException, InterruptedException;

    /**
     * Returns the children of a node.
     *
     * @param path absolute znode path
     * @return child names, empty when the node does not exist
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    List<String> getChildren(ZookeeperPath path) throws KeeperException, InterruptedException;

    /**
     * Reads data and children of several nodes in one batched request.
     *
     * @param paths absolute znode paths
     * @return batched result
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperTreeLevel readLevel(ZookeeperPathSet paths)
            throws KeeperException, InterruptedException;

    /**
     * Reads data of several nodes in one batched request.
     *
     * @param paths absolute znode paths
     * @return raw node data by path, missing paths are absent
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    ZookeeperNodeMap<ZookeeperRawNode> readNodes(ZookeeperPathSet paths)
            throws KeeperException, InterruptedException;

    /**
     * Checks whether a node exists.
     *
     * @param path absolute znode path
     * @return {@code true} when the node exists
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    boolean exists(ZookeeperPath path) throws KeeperException, InterruptedException;

    /**
     * Creates a node with an open ACL.
     *
     * @param path      absolute znode path
     * @param data      raw data, may be {@code null}
     * @param ephemeral whether the node is ephemeral
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void create(ZookeeperPath path, byte[] data, boolean ephemeral)
            throws KeeperException, InterruptedException;

    /**
     * Replaces node data.
     *
     * @param path absolute znode path
     * @param data raw data, may be {@code null}
     * @return whether the node is ephemeral after the update
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    boolean setData(ZookeeperPath path, byte[] data) throws KeeperException, InterruptedException;

    /**
     * Deletes a node.
     *
     * @param path absolute znode path
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void delete(ZookeeperPath path) throws KeeperException, InterruptedException;

    /**
     * Applies planned changes in batched write transactions.
     *
     * @param plan ordered plan
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    void applyMutations(ZookeeperPlan plan) throws KeeperException, InterruptedException;
}
