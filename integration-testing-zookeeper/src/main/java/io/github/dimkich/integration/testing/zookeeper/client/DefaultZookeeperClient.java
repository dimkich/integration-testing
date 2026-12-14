package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import lombok.Getter;
import org.apache.zookeeper.AddWatchMode;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooDefs;
import org.apache.zookeeper.data.Stat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Default framework client of one ZooKeeper connection.
 * <p>
 * The client owns the session lifecycle, the bounded call retries and the batched read and write
 * requests. The storage layer depends on the {@link ZookeeperClient} interface, so a test can
 * decorate the connection without inheriting this implementation.
 * <p>
 * This class is the adapter to the string-based ZooKeeper API. Batched read results are converted
 * to domain paths, so the storage never sees textual map keys.
 * <p>
 * The client is thread-safe and is closed when the Spring context is shut down.
 */
public class DefaultZookeeperClient implements ZookeeperClient {

    @Getter
    private final String name;
    private final ZookeeperSession session;
    private final ZookeeperCallExecutor calls;
    private final ZookeeperMultiReader multiReader;
    private final ZookeeperMultiWriter multiWriter;
    @Getter
    private final int connectionTimeoutMs;

    /**
     * Creates a client for one connection.
     *
     * @param name     logical connection name
     * @param settings resolved connection settings
     */
    public DefaultZookeeperClient(String name, ZookeeperConnectionSettings settings) {
        this.name = name;
        this.session = new ZookeeperSession(name, settings);
        this.calls = new ZookeeperCallExecutor(name, session);
        this.multiReader = new ZookeeperMultiReader(name, calls, settings.batch());
        this.multiWriter = new ZookeeperMultiWriter(calls, settings.batch());
        this.connectionTimeoutMs = settings.connectionTimeoutMs();
    }

    @Override
    public void sync(String path) throws KeeperException, InterruptedException {
        calls.execute("sync " + path, zooKeeper -> {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<KeeperException.Code> result = new AtomicReference<>();
            zooKeeper.sync(path, (rc, ignored, ctx) -> {
                result.set(KeeperException.Code.get(rc));
                latch.countDown();
            }, null);
            if (!latch.await(connectionTimeoutMs, TimeUnit.MILLISECONDS)) {
                throw new ZookeeperClientException("ZooKeeper sync timeout for '" + path
                        + "' on connection '" + name + "'");
            }
            KeeperException.Code code = result.get();
            if (code == KeeperException.Code.OK || code == KeeperException.Code.NONODE) {
                return null;
            }
            throw KeeperException.create(code, path);
        });
    }

    @Override
    public void addWatch(String path, Watcher watcher) throws KeeperException, InterruptedException {
        calls.execute("addWatch " + path, zooKeeper -> {
            zooKeeper.addWatch(path, watcher, AddWatchMode.PERSISTENT_RECURSIVE);
            return null;
        });
    }

    @Override
    public long connectionEpoch() {
        return session.currentConnectionEpoch();
    }

    @Override
    public boolean isConnected() {
        return session.isConnected();
    }

    @Override
    public ZookeeperRawNode getData(String path) throws KeeperException, InterruptedException {
        return calls.execute("getData " + path, zooKeeper -> {
            Stat stat = new Stat();
            try {
                byte[] data = zooKeeper.getData(path, false, stat);
                return new ZookeeperRawNode(data, stat.getEphemeralOwner() != 0L);
            } catch (KeeperException.NoNodeException e) {
                return null;
            }
        });
    }

    @Override
    public List<String> getChildren(String path) throws KeeperException, InterruptedException {
        return calls.execute("getChildren " + path, zooKeeper -> {
            try {
                return zooKeeper.getChildren(path, false);
            } catch (KeeperException.NoNodeException e) {
                return List.of();
            }
        });
    }

    @Override
    public ZookeeperTreeLevel readLevel(List<String> paths)
            throws KeeperException, InterruptedException {
        List<ZookeeperPath> values = new ArrayList<>(paths.size());
        for (String path : paths) {
            values.add(new ZookeeperPath(path));
        }
        return multiReader.readLevel(values);
    }

    @Override
    public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths)
            throws KeeperException, InterruptedException {
        List<ZookeeperPath> values = new ArrayList<>(paths.size());
        for (String path : paths) {
            values.add(new ZookeeperPath(path));
        }
        return multiReader.readNodes(values);
    }

    @Override
    public boolean exists(String path) throws KeeperException, InterruptedException {
        return calls.execute("exists " + path, zooKeeper -> zooKeeper.exists(path, false) != null);
    }

    @Override
    public void create(String path, byte[] data, boolean ephemeral)
            throws KeeperException, InterruptedException {
        calls.execute("create " + path, zooKeeper -> {
            zooKeeper.create(path, data, ZooDefs.Ids.OPEN_ACL_UNSAFE,
                    ephemeral ? CreateMode.EPHEMERAL : CreateMode.PERSISTENT);
            return null;
        });
    }

    @Override
    public boolean setData(String path, byte[] data) throws KeeperException, InterruptedException {
        return calls.execute("setData " + path, zooKeeper -> {
            Stat stat = zooKeeper.setData(path, data, -1);
            return stat != null && stat.getEphemeralOwner() != 0L;
        });
    }

    @Override
    public void delete(String path) throws KeeperException, InterruptedException {
        calls.execute("delete " + path, zooKeeper -> {
            zooKeeper.delete(path, -1);
            return null;
        });
    }

    @Override
    public void applyMutations(List<ZookeeperMutation> mutations) throws KeeperException, InterruptedException {
        multiWriter.apply(new ZookeeperPlan(mutations));
    }

    @Override
    public void close() {
        session.close();
    }
}
