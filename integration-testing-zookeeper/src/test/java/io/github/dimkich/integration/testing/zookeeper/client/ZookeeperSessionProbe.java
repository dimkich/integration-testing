package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionBaseProperties;
import lombok.RequiredArgsConstructor;

import java.util.concurrent.TimeUnit;

/**
 * Test probe of the session lifecycle races that a live connection rarely reproduces.
 * <p>
 * The probe uses the real session implementation with a local endpoint or a closed port, so it
 * exercises the same opening and closing code as the framework client without adding a separate
 * production entry point.
 */
@RequiredArgsConstructor
@SuppressWarnings({"BusyWait", "resource", "ResultOfMethodCallIgnored"})
public class ZookeeperSessionProbe {

    private final ZookeeperConnectionBaseProperties connection;

    /**
     * Interrupts a thread that waits for another thread to open the session.
     *
     * @return results of the opener and the interrupted waiter
     */
    public String openingInterrupted() {
        ZookeeperConnectionBaseProperties dead = new ZookeeperConnectionBaseProperties();
        dead.setConnectString("127.0.0.1:1");
        dead.setConnectionTimeoutMs(2000);
        ZookeeperSession session = new ZookeeperSession("probeOpeningInterrupt",
                dead.resolveClientSettings());
        String[] results = new String[2];
        Thread opener = new Thread(() -> results[0] = acquire(session), "zookeeper-opening-probe");
        Thread waiter = new Thread(() -> results[1] = acquire(session), "zookeeper-waiting-probe");
        opener.setDaemon(true);
        waiter.setDaemon(true);
        try {
            opener.start();
            awaitState(opener, Thread.State.TIMED_WAITING);
            waiter.start();
            awaitState(waiter, Thread.State.WAITING);
            waiter.interrupt();
            opener.join(5000);
            waiter.join(5000);
            return "first=" + results[0] + ",second=" + results[1];
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        } finally {
            session.close();
            Thread.interrupted();
        }
    }

    /**
     * Checks the connected state and ignores an expiration reported by a stale handle.
     *
     * @return connected flags and whether the stale expiration kept the epoch
     */
    public String staleExpirationIgnored() {
        ZookeeperSession session = new ZookeeperSession("probeStaleExpiration",
                connection.resolveClientSettings());
        try {
            boolean before = session.isConnected();
            session.acquire();
            session.acquire();
            boolean connected = session.isConnected();
            long epoch = session.currentConnectionEpoch();
            session.expire(null);
            boolean afterStale = session.isConnected();
            long epochAfter = session.currentConnectionEpoch();
            session.close();
            session.expire(null);
            boolean afterClose = session.isConnected();
            return "before=" + before + ",connected=" + connected + ",stale=" + afterStale
                    + ",epochSame=" + (epoch == epochAfter) + ",closed=" + afterClose;
        } finally {
            session.close();
        }
    }

    private void awaitState(Thread thread, Thread.State state) throws InterruptedException {
        long timeoutMs = 2000;
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (thread.getState() != state && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
    }

    private String acquire(ZookeeperSession session) {
        try {
            session.acquire();
            return "opened";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }
}
