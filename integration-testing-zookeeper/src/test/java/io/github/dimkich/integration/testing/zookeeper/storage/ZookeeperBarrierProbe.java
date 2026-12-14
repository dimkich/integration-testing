package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeLevel;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.WatchedEvent;
import org.apache.zookeeper.Watcher;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Test probe of the change tracker barrier.
 * <p>
 * The probe replaces the ZooKeeper connection with a scripted client, so it can reproduce the
 * recovery paths that a real server only reports during a race: an already existing barrier, a
 * barrier whose parent appears later, a barrier removed between checks and a failed cleanup. The
 * scenarios are deterministic and do not touch the running container.
 */
public class ZookeeperBarrierProbe {

    private final ZookeeperPath path =
            new ZookeeperPath("/.integration-testing-zookeeper/barrier-probe");

    private final ScriptedClient client = new ScriptedClient();
    private final ZookeeperBarrier barrier = new ZookeeperBarrier(client, path);

    /**
     * Creates the barrier when the znode already exists.
     *
     * @return create count
     */
    public String ensureExisting() {
        client.reset();
        client.onCreate = () -> {
            throw new KeeperException.NodeExistsException(path.value());
        };
        return ensure();
    }

    /**
     * Creates the barrier when the parent and the barrier appear between the first attempts.
     *
     * @return create count
     */
    public String ensureRecovers() {
        client.reset();
        Deque<Action> actions = client.createActions;
        actions.add(() -> {
            throw new KeeperException.NoNodeException(path.value());
        });
        actions.add(() -> {
            throw new KeeperException.NodeExistsException(
                    "/.integration-testing-zookeeper");
        });
        actions.add(() -> {
            throw new KeeperException.NodeExistsException(path.value());
        });
        return ensure();
    }

    /**
     * Recreates a barrier that was removed after the tracker started.
     *
     * @return barrier outcome and request counts
     */
    public String awaitRecreates() {
        client.reset();
        client.createActions.add(() -> {
            // The framework subtree already exists; the barrier create succeeds.
        });
        client.updateActions.add(() -> {
            throw new KeeperException.NoNodeException(path.value());
        });
        client.signal = barrier::signal;
        try {
            ZookeeperBarrier.Outcome outcome = barrier.await();
            return "outcome=" + outcome + ",creates=" + client.creates
                    + ",updates=" + client.updates;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Ignores a failed barrier delete during shutdown.
     *
     * @return {@code ok} when the failure is swallowed
     */
    public String closeIgnoresFailure() {
        client.reset();
        client.deleteActions.add(() -> {
            throw new IllegalStateException("Barrier delete failed");
        });
        try {
            barrier.close();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that an interrupted barrier delete restores the interrupt flag.
     *
     * @return whether the flag was restored
     */
    public String closeInterrupted() {
        client.reset();
        client.interruptDelete = true;
        barrier.close();
        return "interrupted=" + Thread.interrupted();
    }

    /**
     * Checks that a disconnected client is not asked to open a new session during shutdown.
     *
     * @return delete count
     */
    public String closeSkipsDisconnected() {
        client.reset();
        client.connected = false;
        barrier.close();
        return "deletes=" + client.deletes;
    }

    /**
     * Checks that only a data change is accepted as a barrier signal.
     *
     * @return whether a creation and a data change are accepted
     */
    public String signalTypes() {
        return "created=" + barrier.signal(event(Watcher.Event.EventType.NodeCreated))
                + ",updated=" + barrier.signal(event(Watcher.Event.EventType.NodeDataChanged));
    }

    private WatchedEvent event(Watcher.Event.EventType type) {
        return new WatchedEvent(type, Watcher.Event.KeeperState.SyncConnected, path.value());
    }

    private String ensure() {
        try {
            barrier.ensure();
            return "creates=" + client.creates;
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * One scripted failure of a client call.
     */
    @FunctionalInterface
    private interface Action {

        void run() throws KeeperException;
    }

    /**
     * Client whose create, update and delete calls run a script.
     */
    private static final class ScriptedClient implements ZookeeperClient {

        private final Deque<Action> createActions = new ArrayDeque<>();
        private final Deque<Action> updateActions = new ArrayDeque<>();
        private final Deque<Action> deleteActions = new ArrayDeque<>();
        private Action onCreate;
        private Consumer<WatchedEvent> signal;
        private boolean connected = true;
        private boolean interruptDelete;
        private int creates;
        private int updates;
        private int deletes;

        private void reset() {
            createActions.clear();
            updateActions.clear();
            deleteActions.clear();
            onCreate = null;
            signal = null;
            connected = true;
            interruptDelete = false;
            creates = 0;
            updates = 0;
            deletes = 0;
        }

        @Override
        public String getName() {
            return "barrierProbe";
        }

        @Override
        public int getConnectionTimeoutMs() {
            return 1000;
        }

        @Override
        public void sync(String path) {
            throw new UnsupportedOperationException("sync");
        }

        @Override
        public void addWatch(String path, Watcher watcher) {
            throw new UnsupportedOperationException("addWatch");
        }

        @Override
        public long connectionEpoch() {
            return 0L;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public ZookeeperRawNode getData(String path) {
            throw new UnsupportedOperationException("getData");
        }

        @Override
        public List<String> getChildren(String path) {
            throw new UnsupportedOperationException("getChildren");
        }

        @Override
        public ZookeeperTreeLevel readLevel(List<String> paths) {
            throw new UnsupportedOperationException("readLevel");
        }

        @Override
        public Map<ZookeeperPath, ZookeeperRawNode> readNodes(List<String> paths) {
            throw new UnsupportedOperationException("readNodes");
        }

        @Override
        public boolean exists(String path) {
            throw new UnsupportedOperationException("exists");
        }

        @Override
        public void create(String path, byte[] data, boolean ephemeral) throws KeeperException {
            creates++;
            if (onCreate != null) {
                onCreate.run();
                return;
            }
            Action action = createActions.poll();
            if (action != null) {
                action.run();
            }
        }

        @Override
        public boolean setData(String path, byte[] data) throws KeeperException {
            updates++;
            Action action = updateActions.poll();
            if (action != null) {
                action.run();
            }
            if (signal != null) {
                signal.accept(new WatchedEvent(Watcher.Event.EventType.NodeDataChanged,
                        Watcher.Event.KeeperState.SyncConnected, path));
            }
            return false;
        }

        @Override
        public void delete(String path) throws KeeperException, InterruptedException {
            deletes++;
            if (interruptDelete) {
                throw new InterruptedException("barrier delete");
            }
            Action action = deleteActions.poll();
            if (action != null) {
                action.run();
            }
        }

        @Override
        public void applyMutations(List<ZookeeperMutation> mutations) {
            throw new UnsupportedOperationException("applyMutations");
        }

        @Override
        public void close() {
            // The probe owns no session.
        }
    }
}
