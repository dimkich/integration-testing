package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeMap;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import lombok.RequiredArgsConstructor;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter from the object-based storage port to the textual ZooKeeper client.
 * <p>
 * The conversion happens only here, at the ZooKeeper API boundary. Test stubs observe the textual
 * client underneath and keep their expected path arguments unchanged.
 */
@RequiredArgsConstructor
public class ZookeeperPathClientAdapter implements ZookeeperPathClient {

    private final ZookeeperClient client;

    @Override
    public String getName() {
        return client.getName();
    }

    @Override
    public int getConnectionTimeoutMs() {
        return client.getConnectionTimeoutMs();
    }

    @Override
    public void sync(ZookeeperPath path) throws KeeperException, InterruptedException {
        client.sync(path.value());
    }

    @Override
    public void addWatch(ZookeeperPath path, Watcher watcher)
            throws KeeperException, InterruptedException {
        client.addWatch(path.value(), watcher);
    }

    @Override
    public long connectionEpoch() {
        return client.connectionEpoch();
    }

    @Override
    public boolean isConnected() {
        return client.isConnected();
    }

    @Override
    public ZookeeperRawNode getData(ZookeeperPath path) throws KeeperException, InterruptedException {
        return client.getData(path.value());
    }

    @Override
    public List<String> getChildren(ZookeeperPath path) throws KeeperException, InterruptedException {
        return client.getChildren(path.value());
    }

    @Override
    public ZookeeperTreeLevel readLevel(ZookeeperPathSet paths)
            throws KeeperException, InterruptedException {
        List<String> values = new ArrayList<>(paths.size());
        for (ZookeeperPath path : paths) {
            values.add(path.value());
        }
        return client.readLevel(values);
    }

    @Override
    public ZookeeperNodeMap<ZookeeperRawNode> readNodes(ZookeeperPathSet paths)
            throws KeeperException, InterruptedException {
        List<String> values = new ArrayList<>(paths.size());
        for (ZookeeperPath path : paths) {
            values.add(path.value());
        }
        return new ZookeeperNodeMap<>(client.readNodes(values));
    }

    @Override
    public boolean exists(ZookeeperPath path) throws KeeperException, InterruptedException {
        return client.exists(path.value());
    }

    @Override
    public void create(ZookeeperPath path, byte[] data, boolean ephemeral)
            throws KeeperException, InterruptedException {
        client.create(path.value(), data, ephemeral);
    }

    @Override
    public boolean setData(ZookeeperPath path, byte[] data)
            throws KeeperException, InterruptedException {
        return client.setData(path.value(), data);
    }

    @Override
    public void delete(ZookeeperPath path) throws KeeperException, InterruptedException {
        client.delete(path.value());
    }

    @Override
    public void applyMutations(ZookeeperPlan plan)
            throws KeeperException, InterruptedException {
        client.applyMutations(plan.mutations());
    }
}
