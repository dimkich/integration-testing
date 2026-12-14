package io.github.dimkich.integration.testing.zookeeper.client;

import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.ZooKeeper;

import java.util.concurrent.TimeUnit;

/**
 * Executes ZooKeeper calls with a bounded retry policy.
 * <p>
 * A connection loss is retried after a short backoff, because the attached session stays alive
 * while the client reconnects. An expired session is dropped immediately and the next attempt
 * opens a fresh session, so a backoff before it would only delay the retry.
 */
@Slf4j
class ZookeeperCallExecutor {

    private final long retrySleepMs = 100L;

    private final String name;
    private final ZookeeperSession session;
    private final long retryBudgetMs;

    ZookeeperCallExecutor(String name, ZookeeperSession session) {
        this.name = name;
        this.session = session;
        this.retryBudgetMs = session == null ? retrySleepMs : session.connectionTimeoutMs();
    }

    /**
     * Executes a call, replacing an expired session and retrying a connection loss.
     *
     * @param description operation description for the debug log
     * @param call        operation to execute
     * @param <T>         result type
     * @return operation result
     * @throws KeeperException      when ZooKeeper reports a failure after all attempts
     * @throws InterruptedException when the thread is interrupted
     */
    <T> T execute(String description, KeeperCall<T> call) throws KeeperException, InterruptedException {
        KeeperException lastFailure = null;
        int retryAttempts = 8;
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(retryBudgetMs);
        for (int attempt = 0; attempt < retryAttempts; attempt++) {
            ZooKeeper current = session.acquire();
            try {
                return call.execute(current);
            } catch (KeeperException.SessionExpiredException e) {
                // The next acquire opens a new session and waits for SyncConnected, so a backoff
                // before it would only delay the retry.
                session.expire(current);
                lastFailure = e;
                continue;
            } catch (KeeperException e) {
                if (isSessionReset(e)) {
                    // The server that owns the session has changed. Reusing the handle would keep
                    // returning the same error, so replace the session.
                    session.expire(current);
                    lastFailure = e;
                    continue;
                }
                if (!isRetryable(e)) {
                    throw e;
                }
                lastFailure = e;
            }
            if (attempt + 1 < retryAttempts) {
                long sleep = retrySleepMs * (attempt + 1);
                if (System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(sleep) >= deadline) {
                    // A request timeout already consumed the retry budget. Do not multiply it by
                    // eight and turn a slow operation into a minute-long shutdown delay.
                    break;
                }
                // The attached session stays alive while the client reconnects, so give it time
                // to restore the connection before the next attempt.
                Thread.sleep(sleep);
            }
        }
        log.debug("ZooKeeper operation '{}' failed on connection '{}'", description, name, lastFailure);
        throw lastFailure;
    }

    /**
     * Returns whether the exception means that the current session handle is no longer usable.
     * The check is by code name because some codes do not exist in every supported ZooKeeper
     * client version.
     */
    private boolean isSessionReset(KeeperException failure) {
        String code = codeName(failure);
        return "SESSIONMOVED".equals(code) || "UNKNOWNSESSION".equals(code);
    }

    /**
     * Returns whether the operation may be repeated on the same session after a short pause.
     */
    private boolean isRetryable(KeeperException failure) {
        String code = codeName(failure);
        return "CONNECTIONLOSS".equals(code)
                || "OPERATIONTIMEOUT".equals(code)
                || "REQUESTTIMEOUT".equals(code)
                || "THROTTLEDOP".equals(code);
    }

    private String codeName(KeeperException failure) {
        KeeperException.Code code = failure.code();
        return code == null ? "" : code.name();
    }

    /**
     * One ZooKeeper operation that receives the currently connected session.
     *
     * @param <T> result type
     */
    @FunctionalInterface
    interface KeeperCall<T> {

        T execute(ZooKeeper zooKeeper) throws KeeperException, InterruptedException;
    }
}
