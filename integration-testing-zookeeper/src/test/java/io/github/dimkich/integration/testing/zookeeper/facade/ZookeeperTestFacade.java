package io.github.dimkich.integration.testing.zookeeper.facade;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.ZooDefs;
import org.apache.zookeeper.ZooKeeper;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Operations of the application under test on a ZooKeeper tree. The facade owns a separate
 * session, so the test proves that the framework client is independent of the SUT client.
 * <p>
 * XML arguments are strings; the facade converts them to domain paths at its boundary.
 */
public class ZookeeperTestFacade {

    private final ZooKeeper zooKeeper;

    public ZookeeperTestFacade(ZooKeeper zooKeeper) {
        this.zooKeeper = zooKeeper;
    }

    public void create(String path, String data) throws KeeperException, InterruptedException {
        zooKeeper.create(path, bytes(data), ZooDefs.Ids.OPEN_ACL_UNSAFE, CreateMode.PERSISTENT);
    }

    public void createEphemeral(String path, String data) throws KeeperException, InterruptedException {
        zooKeeper.create(path, bytes(data), ZooDefs.Ids.OPEN_ACL_UNSAFE, CreateMode.EPHEMERAL);
    }

    public void createNoData(String path) throws KeeperException, InterruptedException {
        zooKeeper.create(path, null, ZooDefs.Ids.OPEN_ACL_UNSAFE, CreateMode.PERSISTENT);
    }

    public void createWithParents(String path, String data) throws KeeperException, InterruptedException {
        for (ZookeeperPath ancestor : new ZookeeperPath(path).ancestors()) {
            try {
                create(ancestor.value(), null);
            } catch (KeeperException.NodeExistsException ignored) {
                // The parent already exists.
            }
        }
        create(path, data);
    }

    public void deleteTree(String path) throws KeeperException, InterruptedException {
        deleteTree(new ZookeeperPath(path));
    }

    private void deleteTree(ZookeeperPath path) throws KeeperException, InterruptedException {
        List<String> children = zooKeeper.getChildren(path.value(), false);
        for (String child : children) {
            deleteTree(path.child(child));
        }
        delete(path.value());
    }

    public void setData(String path, String data) throws KeeperException, InterruptedException {
        zooKeeper.setData(path, bytes(data), -1);
    }

    public void delete(String path) throws KeeperException, InterruptedException {
        zooKeeper.delete(path, -1);
    }

    public String getData(String path) throws KeeperException, InterruptedException {
        byte[] data = zooKeeper.getData(path, false, null);
        return data == null ? null : new String(data, StandardCharsets.UTF_8);
    }

    private byte[] bytes(String data) {
        return data == null ? null : data.getBytes(StandardCharsets.UTF_8);
    }
}
