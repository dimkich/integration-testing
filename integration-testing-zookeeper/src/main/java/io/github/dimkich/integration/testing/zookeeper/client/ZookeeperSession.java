package io.github.dimkich.integration.testing.zookeeper.client;

import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.apache.zookeeper.client.ZKClientConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lifecycle of one ZooKeeper session.
 * <p>
 * The session is opened lazily, reconnects after a connection loss and is recreated after a
 * session expiration. The handle itself is the session identity: an expiration reported for an
 * old handle must not close the handle that has already replaced it.
 * <p>
 * The configured connection timeout is also used as the ZooKeeper request deadline and as the
 * barrier/subscribe wait deadline, so a half-open connection cannot block a test or a context
 * shutdown indefinitely.
 * <p>
 * The class is thread-safe.
 */
@Slf4j
class ZookeeperSession {

    /**
     * Closes a handle that never connected. {@link ZooKeeper#close()} submits a close request and
     * waits for its reply, so a handle that is still trying to connect can block for the whole
     * socket connect timeout. The test thread must not pay that wait, therefore failed handles are
     * closed on a daemon thread. The ZooKeeper send and event threads are daemon as well, so an
     * unfinished close cannot keep the JVM alive.
     */
    private final ExecutorService failedConnectCloser;

    private final String name;
    private final String connectString;
    private final int sessionTimeoutMs;
    private final int connectionTimeoutMs;
    private final String authScheme;
    private final String auth;
    private final Object connectionLock = new Object();
    private final Queue<ZooKeeper> pendingCloses = new ConcurrentLinkedQueue<>();
    private final AtomicLong connectionEpoch = new AtomicLong();

    private ZooKeeper zooKeeper;
    private boolean opening;
    private boolean closed;

    ZookeeperSession(String name, ZookeeperConnectionSettings settings) {
        this.failedConnectCloser = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "zookeeper-failed-connect-close-" + name);
            thread.setDaemon(true);
            return thread;
        });
        this.name = name;
        this.connectString = settings.connectString();
        this.sessionTimeoutMs = settings.sessionTimeoutMs();
        this.connectionTimeoutMs = settings.connectionTimeoutMs();
        this.authScheme = settings.authScheme();
        this.auth = settings.auth();
    }

    /**
     * Returns the current session, creating a new one when the previous session is closed or
     * expired.
     *
     * @return connected session
     */
    ZooKeeper acquire() {
        closePending();
        while (true) {
            synchronized (connectionLock) {
                if (closed) {
                    throw closedFailure();
                }
                if (zooKeeper != null && zooKeeper.getState().isAlive()) {
                    return zooKeeper;
                }
                if (opening) {
                    awaitOpening();
                    continue;
                }
                opening = true;
                enqueueClose(zooKeeper);
                zooKeeper = null;
            }
            ZooKeeper created;
            try {
                created = open();
            } catch (RuntimeException | Error e) {
                finishOpening();
                throw e;
            }
            synchronized (connectionLock) {
                opening = false;
                connectionLock.notifyAll();
                if (!closed) {
                    zooKeeper = created;
                    return created;
                }
            }
            // The session was closed while it was being opened. Do not install the handle and do
            // not make the closing thread wait for a connection that is already in flight.
            closeAsynchronously(created);
            throw closedFailure();
        }
    }

    /**
     * Returns the connection epoch. The value changes when the session is opened, replaced or
     * closed, and on every reconnect within the same session, so a caller can detect that watch
     * registrations are lost or that events might have been missed.
     *
     * @return current connection epoch
     */
    long currentConnectionEpoch() {
        return connectionEpoch.get();
    }

    /**
     * Returns the request and connection timeout in milliseconds.
     *
     * @return timeout used for the ZooKeeper request deadline and retry budget
     */
    int connectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    /**
     * Returns whether the current handle has a live connection to a server.
     *
     * @return {@code true} when the session is connected
     */
    boolean isConnected() {
        synchronized (connectionLock) {
            return !closed && zooKeeper != null && zooKeeper.getState().isConnected();
        }
    }

    /**
     * Drops the session reported by the handle. A stale handle is ignored, so an expiration of an
     * old session cannot close the session that has already replaced it.
     *
     * @param handle session handle that reported an expiration
     */
    void expire(ZooKeeper handle) {
        synchronized (connectionLock) {
            if (closed || zooKeeper != handle) {
                return;
            }
            zooKeeper = null;
            connectionEpoch.incrementAndGet();
            enqueueClose(handle);
            connectionLock.notifyAll();
        }
    }

    /**
     * Closes the session. The method is idempotent and terminal: a later operation fails instead
     * of opening a new session, so a shutdown cannot be defeated by an in-flight retry.
     */
    void close() {
        synchronized (connectionLock) {
            if (!closed) {
                closed = true;
                connectionEpoch.incrementAndGet();
            }
            ZooKeeper current = zooKeeper;
            zooKeeper = null;
            if (current != null) {
                // A connected handle can send the close request immediately. A handle that is
                // still connecting would make the caller wait for the whole connect timeout, so
                // it is closed in the background. The close is terminal either way.
                if (current.getState().isConnected()) {
                    enqueueClose(current);
                } else {
                    closeAsynchronously(current);
                }
            }
            connectionLock.notifyAll();
        }
        closePending();
    }

    /**
     * Waits until the thread that is opening the session finishes or the session is closed.
     */
    private void awaitOpening() {
        try {
            connectionLock.wait();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ZookeeperClientException("Interrupted while waiting for ZooKeeper connection '"
                    + name + "'", e);
        }
    }

    private void finishOpening() {
        synchronized (connectionLock) {
            opening = false;
            connectionLock.notifyAll();
        }
    }

    private ZookeeperClientException closedFailure() {
        return new ZookeeperClientException("ZooKeeper connection '" + name + "' is closed");
    }

    private ZooKeeper open() {
        CountDownLatch connected = new CountDownLatch(1);
        Watcher watcher = event -> {
            if (event.getType() != Watcher.Event.EventType.None) {
                return;
            }
            Watcher.Event.KeeperState state = event.getState();
            if (state == Watcher.Event.KeeperState.SyncConnected
                    || state == Watcher.Event.KeeperState.ConnectedReadOnly) {
                connectionEpoch.incrementAndGet();
                connected.countDown();
            } else if (state == Watcher.Event.KeeperState.Expired) {
                // acquire() will replace the closed handle; the epoch change tells the caller
                // that the watch registered on the old session is gone.
                connectionEpoch.incrementAndGet();
            }
        };
        ZooKeeper created = null;
        try {
            ZKClientConfig clientConfig = new ZKClientConfig();
            // The ZooKeeper client waits for a response forever by default. The framework
            // connection timeout is also the request deadline: a half-open connection must not
            // block a test, a barrier drain or a context shutdown indefinitely.
            clientConfig.setProperty(ZKClientConfig.ZOOKEEPER_REQUEST_TIMEOUT,
                    Long.toString(connectionTimeoutMs));
            created = new ZooKeeper(connectString, sessionTimeoutMs, watcher, clientConfig);
            if (auth != null) {
                created.addAuthInfo(authScheme, auth.getBytes(StandardCharsets.UTF_8));
            }
            if (!connected.await(connectionTimeoutMs, TimeUnit.MILLISECONDS)) {
                closeAsynchronously(created);
                throw new ZookeeperClientException("ZooKeeper connection '" + name
                        + "' is not reachable at " + connectString + " within "
                        + connectionTimeoutMs + " ms");
            }
            return created;
        } catch (IOException e) {
            throw new ZookeeperClientException("Cannot create ZooKeeper connection '" + name
                    + "' at " + connectString, e);
        } catch (InterruptedException e) {
            closeAsynchronously(created);
            Thread.currentThread().interrupt();
            throw new ZookeeperClientException("Interrupted while connecting to ZooKeeper '"
                    + name + "' at " + connectString, e);
        } catch (RuntimeException e) {
            closeAsynchronously(created);
            throw e;
        }
    }

    /**
     * Closes a handle without blocking the caller.
     * <p>
     * A normal close waits until the close request is answered. A handle that is still trying to
     * connect, or a handle that finished opening after the session was closed, can wait for the
     * whole socket connect timeout, so the close runs on a daemon thread. The handle is not added
     * to {@link #pendingCloses}: the background task owns it until it is really closed.
     *
     * @param zooKeeper handle to close, may be {@code null}
     */
    private void closeAsynchronously(ZooKeeper zooKeeper) {
        if (zooKeeper != null) {
            failedConnectCloser.execute(() -> closeQuietly(zooKeeper));
        }
    }

    private void enqueueClose(ZooKeeper zooKeeper) {
        if (zooKeeper != null) {
            pendingCloses.add(zooKeeper);
        }
    }

    private void closePending() {
        if (pendingCloses.isEmpty()) {
            return;
        }
        List<ZooKeeper> pending = new ArrayList<>();
        ZooKeeper current;
        while ((current = pendingCloses.poll()) != null) {
            pending.add(current);
        }
        for (ZooKeeper zooKeeper : pending) {
            if (!closeQuietly(zooKeeper)) {
                pendingCloses.add(zooKeeper);
            }
        }
    }

    private boolean closeQuietly(ZooKeeper zooKeeper) {
        boolean interrupted = Thread.interrupted();
        try {
            zooKeeper.close();
            return true;
        } catch (InterruptedException e) {
            interrupted = true;
            log.debug("Interrupted while closing ZooKeeper session");
            return false;
        } catch (RuntimeException e) {
            log.debug("Cannot close ZooKeeper session: {}", e.getMessage());
            return true;
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
