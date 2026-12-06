package io.github.dimkich.integration.testing.s3.storage.prefetch;

import lombok.experimental.UtilityClass;

/**
 * Daemon thread helpers shared by the notification listener and the download worker.
 */
@UtilityClass
class S3PrefetchThreads {

    private static final long STOP_TIMEOUT_MS = 5000;

    /**
     * Starts a named daemon thread.
     *
     * @param name thread name
     * @param task task to run
     * @return started thread
     */
    static Thread start(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    /**
     * Interrupts a thread when it is known.
     *
     * @param thread thread, may be {@code null}
     */
    static void interrupt(Thread thread) {
        if (null != thread) {
            thread.interrupt();
        }
    }

    /**
     * Waits for a thread to finish within the stop timeout.
     *
     * @param thread thread, may be {@code null}
     */
    static void join(Thread thread) {
        if (null == thread || thread == Thread.currentThread()) {
            return;
        }
        try {
            thread.join(STOP_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
