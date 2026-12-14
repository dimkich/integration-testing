package io.github.dimkich.integration.testing.zookeeper.facade;

import io.github.dimkich.integration.testing.zookeeper.client.DefaultZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClientException;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionBaseProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperApplyMode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperSeeder;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTestDataStorage;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTreeReader;
import lombok.RequiredArgsConstructor;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooDefs;
import org.apache.zookeeper.ZooKeeper;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Test probe of the framework ZooKeeper client, reader and seeder.
 * <p>
 * An XML case cannot expect an exception from the regular test lifecycle, so the probe invokes
 * the operation under test directly and returns the simple name of the failure. Stubs declared in
 * the XML file are active only while the test method runs, therefore the probe sees the same
 * simulated ZooKeeper errors as application code would.
 */
@RequiredArgsConstructor
@SuppressWarnings({"ResultOfMethodCallIgnored", "TryFinallyCanBeTryWithResources"})
public class ZookeeperFailureProbe {

    private final ZookeeperPath protectedPath = new ZookeeperPath("/test/protected");

    private final ZookeeperClient client;
    private final ZookeeperTreeReader reader;
    private final ZookeeperSeeder seeder;
    private final ZookeeperTestDataStorage storage;
    private final ZookeeperConnectionProperties connection;

    /**
     * Reads the children of a node through the framework client.
     *
     * @param path absolute znode path
     * @return child count, or the simple name of the failure
     */
    public String getChildren(String path) {
        try {
            return String.valueOf(client.getChildren(path).size());
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Reads a node through the framework client.
     *
     * @param path absolute znode path
     * @return {@code ok}, {@code null}, or the simple name of the failure
     */
    public String getData(String path) {
        try {
            ZookeeperRawNode data = client.getData(path);
            return data == null ? "null" : "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Synchronizes a missing path, which ZooKeeper reports as {@code NONODE}.
     *
     * @return {@code ok} when the missing node is accepted
     */
    public String syncMissing() {
        try {
            client.sync("/test/missing-sync-probe");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Creates a child, reads the managed tree through the framework reader and removes the child.
     * <p>
     * The child is created inside the test, so the baseline snapshot taken before the test does not
     * visit the path and the stub declared for it is matched only by the probe.
     *
     * @param path absolute znode path
     * @param data logical node data
     * @return {@code ok} or the simple name of the failure
     */
    public String snapshotWithChild(String path, String data) {
        boolean created = false;
        try {
            client.create(path, data.getBytes(StandardCharsets.UTF_8), false);
            created = true;
            reader.snapshot();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (created) {
                try {
                    client.delete(path);
                } catch (Exception ignored) {
                    // The test asserts the reader failure, not the cleanup.
                }
            }
        }
    }

    /**
     * Applies a declaration additively, as a part does.
     *
     * @param path      absolute znode path
     * @param data      logical node data
     * @param ephemeral whether the node is declared ephemeral
     * @return {@code ok} or the simple name of the failure
     */
    public String applyAdditive(String path, String data, boolean ephemeral) {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put(path, new ZookeeperNode(data, ephemeral));
        return applyDeclared(declared);
    }

    /**
     * Applies an empty authoritative declaration, so every managed node is removed.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String applyFullEmpty() {
        Map<Object, Object> declared = new LinkedHashMap<>();
        try {
            seeder.apply(declared, declared, ZookeeperApplyMode.FULL);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Removes every managed node through the storage API.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String clearAll() {
        try {
            storage.clearAll();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Reads the whole managed tree while it contains a node protected by a creator-only ACL.
     * <p>
     * The framework session has no authentication, so the batched read reports {@code NOAUTH} for
     * the protected node instead of its data.
     *
     * @return {@code read-allowed} or the simple name of the failure
     */
    public String readProtectedTree() {
        ZooKeeper secured = null;
        try {
            secured = openSecured();
            createProtected(secured);
            reader.read();
            return "read-allowed";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            closeSecured(secured);
            clearStorageQuietly();
        }
    }

    /**
     * Reads only the protected node, so the partial read path reports {@code NOAUTH}.
     *
     * @return {@code read-allowed} or the simple name of the failure
     */
    public String readProtectedNodes() {
        ZooKeeper secured = null;
        try {
            secured = openSecured();
            createProtected(secured);
            reader.read(new ZookeeperPathSet(List.of(protectedPath)));
            return "read-allowed";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            closeSecured(secured);
            clearStorageQuietly();
        }
    }

    /**
     * Closes the framework client twice to prove that closing is idempotent.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String closeClient() {
        ZookeeperClient dedicated = new DefaultZookeeperClient("probeClose",
                baseProperties().resolveClientSettings());
        try {
            dedicated.getData("/");
            dedicated.close();
            dedicated.close();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            dedicated.close();
            // The stubbed close may report InterruptedException and restore the flag.
            Thread.interrupted();
        }
    }

    /**
     * Closes a client while another thread is opening its session.
     * <p>
     * Closing must not wait for the connection timeout: the session opener runs outside the
     * connection lock and observes the closed flag when it finishes.
     *
     * @return whether the close was fast and the opening operation was rejected
     */
    public String closeWhileOpening() {
        ZookeeperConnectionBaseProperties properties = new ZookeeperConnectionBaseProperties();
        properties.setConnectString("127.0.0.1:1");
        properties.setConnectionTimeoutMs(1000);
        ZookeeperClient dedicated = new DefaultZookeeperClient("probeOpening",
                properties.resolveClientSettings());
        String[] results = new String[2];
        CountDownLatch ready = new CountDownLatch(2);
        Thread first = openingWorker(dedicated, results, 0, ready);
        Thread second = openingWorker(dedicated, results, 1, ready);
        try {
            first.start();
            second.start();
            ready.await(5, TimeUnit.SECONDS);
            Thread.sleep(100);
            long startedAt = System.nanoTime();
            dedicated.close();
            long closeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            first.join(5000);
            second.join(5000);
            return "closeFast=" + (closeMs < 800) + ",first=" + results[0]
                    + ",second=" + results[1];
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            dedicated.close();
            Thread.interrupted();
        }
    }

    private Thread openingWorker(ZookeeperClient dedicated, String[] results, int index,
                                 CountDownLatch ready) {
        Thread worker = new Thread(() -> {
            ready.countDown();
            try {
                dedicated.getData("/");
                results[index] = "opened";
            } catch (ZookeeperClientException e) {
                results[index] = "closed";
            } catch (Exception e) {
                results[index] = e.getClass().getSimpleName();
            }
        }, "zookeeper-close-opening-probe-" + index);
        worker.setDaemon(true);
        return worker;
    }

    /**
     * Checks that a closed client cannot silently open a new session.
     *
     * @return {@code closed} when the next operation fails
     */
    public String closeIsTerminal() {
        ZookeeperClient dedicated = new DefaultZookeeperClient("probeClosed",
                baseProperties().resolveClientSettings());
        try {
            dedicated.getData("/");
            dedicated.close();
            dedicated.getData("/");
            return "reopened";
        } catch (ZookeeperClientException e) {
            return "closed";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            dedicated.close();
            Thread.interrupted();
        }
    }

    /**
     * Checks whether a node exists through the framework client.
     *
     * @param path absolute znode path
     * @return {@code true}, {@code false}, or the simple name of the failure
     */
    public String exists(String path) {
        try {
            return String.valueOf(client.exists(path));
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Connects a dedicated client with digest authentication.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String connectWithAuth() {
        ZookeeperConnectionBaseProperties properties = baseProperties();
        properties.setAuthScheme("digest");
        properties.setAuth("user:password");
        return connect(properties, "probeAuth");
    }

    /**
     * Connects a dedicated client built from the host and port instead of the connect string.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String connectByHostAndPort() {
        String connectString = connection.getConnectString();
        int separator = connectString.lastIndexOf(':');
        ZookeeperConnectionBaseProperties properties = new ZookeeperConnectionBaseProperties();
        properties.setHost(connectString.substring(0, separator));
        properties.setPort(Integer.parseInt(connectString.substring(separator + 1)));
        properties.setConnectionTimeoutMs(2000);
        return connect(properties, "probeHostPort");
    }

    /**
     * Tries to connect to a closed port with a short connection timeout.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String connectTimeout() {
        ZookeeperConnectionBaseProperties properties = new ZookeeperConnectionBaseProperties();
        properties.setConnectString("127.0.0.1:1");
        properties.setConnectionTimeoutMs(200);
        return connect(properties, "probeTimeout");
    }

    /**
     * Tries to connect to a host that cannot be resolved.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String connectInvalidHost() {
        ZookeeperConnectionBaseProperties properties = new ZookeeperConnectionBaseProperties();
        properties.setConnectString("no-such-host.invalid:2181");
        properties.setConnectionTimeoutMs(500);
        return connect(properties, "probeInvalidHost");
    }

    /**
     * Interrupts the current thread before connecting.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String connectInterrupted() {
        ZookeeperConnectionBaseProperties properties = baseProperties();
        properties.setConnectionTimeoutMs(2000);
        ZookeeperClient dedicated = new DefaultZookeeperClient("probeInterrupted", properties.resolveClientSettings());
        try {
            Thread.currentThread().interrupt();
            dedicated.getData("/");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            Thread.interrupted();
            dedicated.close();
        }
    }

    /**
     * Declares one node, which validates the key and the path.
     *
     * @param path declared path
     * @return {@code ok} or the simple name of the failure
     */
    public String declare(String path) {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put(path, "value");
        return applyDeclared(declared);
    }

    /**
     * Declares a node with a non-string key.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String declareNonStringKey() {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put(42, "value");
        return applyDeclared(declared);
    }

    /**
     * Declares a node inside the ignored schema.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String declareIgnored() {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/technical/probe", "value");
        return applyDeclared(declared);
    }

    /**
     * Declares an ephemeral node together with its child.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String declareEphemeralTree() {
        Map<Object, Object> declared = new LinkedHashMap<>();
        declared.put("/test/probe-ephemeral", new ZookeeperNode("parent", true));
        declared.put("/test/probe-ephemeral/child", new ZookeeperNode("child"));
        return applyDeclared(declared);
    }

    private ZooKeeper openSecured() throws Exception {
        CountDownLatch connected = new CountDownLatch(1);
        ZooKeeper secured = new ZooKeeper(connection.getConnectString(), 30000, event -> {
            if (event.getType() == Watcher.Event.EventType.None
                    && event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                connected.countDown();
            }
        });
        if (!connected.await(10, TimeUnit.SECONDS)) {
            secured.close();
            throw new IllegalStateException("Probe ZooKeeper client is not connected");
        }
        secured.addAuthInfo("digest", "probe:secret".getBytes(StandardCharsets.UTF_8));
        return secured;
    }

    private void createProtected(ZooKeeper secured) throws Exception {
        secured.create(protectedPath.value(), "secret".getBytes(StandardCharsets.UTF_8),
                ZooDefs.Ids.CREATOR_ALL_ACL, CreateMode.PERSISTENT);
    }

    private void closeSecured(ZooKeeper secured) {
        if (secured == null) {
            return;
        }
        try {
            secured.delete(protectedPath.value(), -1);
        } catch (Exception ignored) {
            // The node was not created or was already removed.
        }
        try {
            secured.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void clearStorageQuietly() {
        try {
            storage.clearAll();
        } catch (Exception ignored) {
            // The test asserts the read failure, not the cleanup.
        }
    }

    private String applyDeclared(Map<Object, Object> declared) {
        try {
            seeder.apply(declared, declared, ZookeeperApplyMode.ADDITIVE);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private String connect(ZookeeperConnectionBaseProperties properties, String name) {
        ZookeeperClient dedicated = new DefaultZookeeperClient(name, properties.resolveClientSettings());
        try {
            dedicated.getData("/");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            dedicated.close();
        }
    }

    private ZookeeperConnectionBaseProperties baseProperties() {
        ZookeeperConnectionBaseProperties properties = new ZookeeperConnectionBaseProperties();
        properties.setConnectString(connection.getConnectString());
        properties.setSessionTimeoutMs(connection.getSessionTimeoutMs());
        properties.setConnectionTimeoutMs(connection.getConnectionTimeoutMs());
        return properties;
    }
}
