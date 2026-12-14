package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClientException;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperPathClientAdapter;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChange;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChangeSource;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperEventKind;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperEventLedger;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.WatchedEvent;
import org.apache.zookeeper.Watcher;

import java.util.Collection;
import java.util.UUID;

/**
 * Tracks changes of the managed subtree with one persistent recursive watch.
 * <p>
 * The watch is registered on the server root, so it also covers a managed root that does not
 * exist yet. Events outside the managed subtree, inside the reserved subtrees and inside ignored
 * path schemas are ignored. The watch callback runs on the ZooKeeper event thread, therefore a
 * plain {@code sync} is not a deterministic drain: the sync response may be processed before the
 * callback. The tracker writes a framework barrier znode after the sync point; its watch event is
 * queued after all earlier events, so waiting for the barrier event guarantees that every earlier
 * callback has already run. The barrier protocol is owned by {@link ZookeeperBarrier}, the event
 * accounting by {@link ZookeeperEventLedger}.
 * <p>
 * A successful check also means that the connected server has applied every change reported by
 * the watch, so a following read may skip its own {@code sync}. A missing barrier or watch
 * registration disables the tracker and the storage falls back to the regular full reads. The
 * tracker is thread-safe; the storage calls it from the test thread and from the diff thread, but
 * never concurrently.
 * <p>
 * The storage reports its own baseline writes with {@link #creditOwnMutations(Collection)}, so a
 * following check can recognize the events of those writes.
 */
@Slf4j
public class ZookeeperChangeTracker implements ZookeeperChangeSource {

    private final ZookeeperPath anchor = new ZookeeperPath("/");

    private final ZookeeperPathClient client;
    private final ZookeeperScope scope;
    private final boolean enabled;
    private final ZookeeperBarrier barrier;
    private final ZookeeperEventLedger ledger = new ZookeeperEventLedger();
    private final Object lock = new Object();
    private final Watcher watcher = this::onEvent;

    private volatile boolean available;
    private long watchEpoch = -1L;
    private volatile boolean started;
    private volatile boolean closed;
    private boolean lost;
    private boolean drained;

    /**
     * Creates a tracker for one connection.
     *
     * @param client     framework client of the connection
     * @param scope      managed area of the connection
     * @param connection connection settings
     * @param reservedPaths reserved subtrees of the framework namespace
     */
    public ZookeeperChangeTracker(ZookeeperClient client, ZookeeperScope scope,
                                  ZookeeperConnectionProperties connection,
                                  ZookeeperReservedPaths reservedPaths) {
        this(new ZookeeperPathClientAdapter(client), scope, connection, reservedPaths);
    }

    /**
     * Creates a tracker for one connection from the domain-facing client.
     *
     * @param client     domain-facing client of the connection
     * @param scope      managed area of the connection
     * @param connection connection settings
     * @param reservedPaths reserved subtrees of the framework namespace
     */
    public ZookeeperChangeTracker(ZookeeperPathClient client, ZookeeperScope scope,
                                  ZookeeperConnectionProperties connection,
                                  ZookeeperReservedPaths reservedPaths) {
        this.client = client;
        this.scope = scope;
        this.enabled = connection.resolveWatchChanges();
        this.barrier = new ZookeeperBarrier(client,
                reservedPaths.getFramework().child("barrier-" + UUID.randomUUID()));
    }

    /**
     * Starts change tracking. The method is idempotent. It creates the framework barrier and
     * registers the watch; a failure disables the tracker and leaves the storage on full reads.
     */
    @Override
    public void start() {
        if (closed || !enabled || started) {
            return;
        }
        synchronized (lock) {
            if (closed || started) {
                return;
            }
            started = true;
            try {
                barrier.ensure();
                registerWatch();
                ledger.reset();
                available = true;
                log.debug("ZooKeeper change tracker started on connection '{}'", client.getName());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                available = false;
                log.info("ZooKeeper change tracking is disabled on connection '{}': {}",
                        client.getName(), e.getMessage());
            } catch (Exception e) {
                available = false;
                log.info("ZooKeeper change tracking is disabled on connection '{}': {}",
                        client.getName(), e.getMessage());
            }
        }
    }

    /**
     * Opens a new wait-completion window. The method never blocks and never touches ZooKeeper.
     * <p>
     * A tracker that failed in the previous window is re-armed, so the next test retries the
     * activation instead of staying disabled for the rest of the suite.
     */
    public void startWaitWindow() {
        if (closed || !enabled) {
            return;
        }
        synchronized (lock) {
            if (closed) {
                return;
            }
            drained = false;
            if (!available) {
                started = false;
            }
            ledger.takeActivity();
        }
    }

    /**
     * Pumps the barrier and atomically takes the activity accumulated since the previous call.
     * <p>
     * This is the {@code WaitCompletion} step of the connection. Unlike {@link #check()}, it does
     * not consume the changed paths: the storage still receives them from {@link #check()} when
     * it reads the tree. An enabled tracker that cannot use its watch or barrier fails fast
     * instead of reporting a false quiescence.
     *
     * @return {@code true} when managed watch events were recorded since the previous call
     * @throws ZookeeperClientException when the watch or the barrier is unavailable
     */
    public boolean awaitAndCheckActivity() {
        if (closed || !enabled) {
            return false;
        }
        synchronized (lock) {
            if (closed) {
                return false;
            }
            if (!started) {
                start();
                // The gap before the activation was not observed; the following read must be full.
                lost = true;
            }
            if (!available) {
                throw new ZookeeperClientException("ZooKeeper change tracking is unavailable on "
                        + "connection '" + client.getName() + "'");
            }
            if (registrationFailed()) {
                throw new ZookeeperClientException("ZooKeeper watch registration failed on "
                        + "connection '" + client.getName() + "'");
            }
            drained = false;
            ZookeeperBarrier.Outcome outcome = drainOutcome();
            if (outcome == ZookeeperBarrier.Outcome.TIMED_OUT) {
                throw new ZookeeperClientException("ZooKeeper change tracker barrier timed out on "
                        + "connection '" + client.getName() + "'");
            }
            if (outcome != ZookeeperBarrier.Outcome.DRAINED) {
                throw new ZookeeperClientException("ZooKeeper change tracker barrier failed on "
                        + "connection '" + client.getName() + "'");
            }
            drained = true;
            return ledger.takeActivity();
        }
    }

    /**
     * Returns whether the tracker is enabled and its watch and barrier are working.
     *
     * @return {@code true} when the tracker can skip full reads
     */
    @Override
    public boolean isActive() {
        return !closed && enabled && started && available;
    }

    /**
     * Checks whether the managed subtree changed since the previous check and drains the event
     * queue with the barrier write.
     * <p>
     * A result other than {@link ZookeeperChange.Unavailable} means that the barrier write succeeded
     * and the connected server has applied every earlier change, so the caller may skip its own
     * {@code sync} before the following read.
     *
     * @return check result with the paths reported since the previous check
     */
    @Override
    public ZookeeperChange check() {
        if (closed || !enabled) {
            return new ZookeeperChange.Unavailable();
        }
        synchronized (lock) {
            if (closed) {
                return new ZookeeperChange.Unavailable();
            }
            if (!started) {
                start();
                if (!available || drainFailed()) {
                    discardEvents();
                    return new ZookeeperChange.Unavailable();
                }
                discardEvents();
                return new ZookeeperChange.Lost();
            }
            long epoch = watchEpoch;
            if (!available || registrationFailed()) {
                discardEvents();
                return new ZookeeperChange.Unavailable();
            }
            if (watchEpoch != epoch) {
                // The drain made by the wait-completion phase belongs to the previous session.
                drained = false;
            }
            if (!drained && drainFailed()) {
                discardEvents();
                return new ZookeeperChange.Unavailable();
            }
            drained = false;
            boolean watchLost = lost;
            lost = false;
            if (watchLost) {
                ledger.reset();
                return new ZookeeperChange.Lost();
            }
            return ledger.take();
        }
    }

    /**
     * Credits writes that the storage performed while establishing its baseline.
     * <p>
     * The events of these writes arrive asynchronously, so a following check can recognize them
     * only by the number of events per path. A path is suppressed only when the number of its
     * events matches the number of credited writes exactly; an extra event (an external write) or
     * a missing event makes the path readable.
     *
     * @param paths paths written by the storage; duplicates mean repeated writes of one path
     */
    public void creditOwnWrites(Collection<ZookeeperPath> paths) {
        if (!enabled || paths.isEmpty()) {
            return;
        }
        ledger.credit(paths);
    }

    /**
     * Credits the writes that the storage performed while establishing its baseline.
     *
     * @param mutations executed mutations
     */
    public void creditOwnMutations(Collection<ZookeeperMutation> mutations) {
        if (!enabled || mutations.isEmpty()) {
            return;
        }
        ledger.creditMutations(mutations);
    }

    /**
     * Credits the writes that an executed plan performed while establishing its baseline.
     *
     * @param plan executed plan
     */
    public void creditOwnMutations(ZookeeperPlan plan) {
        if (!enabled || plan.isEmpty()) {
            return;
        }
        ledger.creditMutations(plan.mutations());
    }

    @Override
    public void credit(ZookeeperPlan plan) {
        if (plan == null) {
            throw new IllegalArgumentException("A write credit requires a plan");
        }
        creditOwnMutations(plan);
    }

    /**
     * Checks whether the managed subtree is unchanged since the previous check.
     *
     * @return {@code true} when nothing changed; {@code false} when the caller must read the tree
     */
    public boolean unchangedSinceLastCheck() {
        return check().isUnchanged();
    }

    private boolean drainFailed() {
        return drainOutcome() != ZookeeperBarrier.Outcome.DRAINED;
    }

    private ZookeeperBarrier.Outcome drainOutcome() {
        ZookeeperBarrier.Outcome outcome = barrier.await();
        if (outcome == ZookeeperBarrier.Outcome.TIMED_OUT) {
            available = false;
        }
        return outcome;
    }

    private void discardEvents() {
        ledger.reset();
        lost = false;
        drained = false;
    }

    private boolean registrationFailed() {
        long epoch = client.connectionEpoch();
        if (epoch == watchEpoch) {
            return false;
        }
        lost = true;
        try {
            // A reconnect can lose events that happened while the connection was down; a new
            // session also loses the watch itself. Re-registering covers both cases.
            registerWatch();
            log.debug("ZooKeeper change tracker re-registered on connection '{}'", client.getName());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            available = false;
            log.info("ZooKeeper change tracking is disabled on connection '{}': {}", client.getName(),
                    e.getMessage());
            return true;
        } catch (Exception e) {
            available = false;
            log.info("ZooKeeper change tracking is disabled on connection '{}': {}",
                    client.getName(), e.getMessage());
            return true;
        }
    }

    /**
     * Registers the persistent recursive watch and verifies that the connection did not change
     * while the registration was in flight.
     * <p>
     * The registration request and the connection epoch read are not atomic. A session that is
     * replaced between them would leave the watch on the old handle while the tracker records the
     * epoch of the new one, silently losing all later events. The same watcher instance is reused
     * on every attempt, so a repeated client registration is deduplicated by the ZooKeeper watch
     * manager.
     *
     * @throws KeeperException      when ZooKeeper reports a failure
     * @throws InterruptedException when the thread is interrupted
     */
    private void registerWatch() throws KeeperException, InterruptedException {
        int watchRegistrationAttempts = 3;
        for (int attempt = 0; attempt < watchRegistrationAttempts; attempt++) {
            long before = client.connectionEpoch();
            client.addWatch(anchor, watcher);
            long after = client.connectionEpoch();
            if (before == after) {
                watchEpoch = after;
                return;
            }
            lost = true;
        }
        throw new ZookeeperClientException("ZooKeeper watch registration did not stabilize on "
                + "connection '" + client.getName() + "'");
    }

    private ZookeeperEventKind eventKind(Watcher.Event.EventType type) {
        if (type == null) {
            return ZookeeperEventKind.NONE;
        }
        return switch (type) {
            case NodeCreated -> ZookeeperEventKind.CREATED;
            case NodeDeleted -> ZookeeperEventKind.DELETED;
            case NodeDataChanged -> ZookeeperEventKind.DATA_CHANGED;
            case NodeChildrenChanged -> ZookeeperEventKind.CHILDREN_CHANGED;
            default -> ZookeeperEventKind.NONE;
        };
    }

    private void onEvent(WatchedEvent event) {
        try {
            String eventPath = event.getPath();
            if (eventPath == null) {
                return;
            }
            if (barrier.signal(event)) {
                return;
            }
            ZookeeperPath path = new ZookeeperPath(eventPath);
            if (!path.equals(scope.rootPath()) && !scope.contains(path)) {
                return;
            }
            if (!scope.isManaged(path)) {
                return;
            }
            ZookeeperEventKind kind = eventKind(event.getType());
            if (kind != ZookeeperEventKind.NONE) {
                ledger.record(path, kind);
            }
        } catch (RuntimeException e) {
            log.debug("ZooKeeper change tracker ignored an event: {}", e.getMessage());
        }
    }

    /**
     * Removes the framework barrier znode. The watch disappears with the session.
     * <p>
     * The method is idempotent and terminal: a later {@link #start()} or {@link #check()} must not
     * recreate the barrier or the watch. The shutdown listener may close the tracker before Spring
     * destroys the bean, and a repeated delete after the client was closed would open a new
     * session only to fail against the stopped server.
     */
    @PreDestroy
    public void close() {
        boolean hadStarted;
        synchronized (lock) {
            if (closed) {
                return;
            }
            closed = true;
            hadStarted = started;
            started = false;
            available = false;
            drained = false;
        }
        if (hadStarted) {
            barrier.close();
        }
    }
}
