package io.github.dimkich.integration.testing.s3.storage.prefetch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.atomic.LongAdder;

/**
 * Diagnostic counters of one prefetcher.
 * <p>
 * Events, skips and removals are counted by {@link S3PrefetchEvents}; downloads, uses and failures
 * by {@link S3PrefetchWorker}. The counters are reset by {@link #log(String)}, so every test logs
 * only its own prefetch activity.
 */
@Slf4j
@RequiredArgsConstructor
public class S3PrefetchStats {

    private final LongAdder events = new LongAdder();
    private final LongAdder fetched = new LongAdder();
    private final LongAdder used = new LongAdder();
    private final LongAdder skipped = new LongAdder();
    private final LongAdder removed = new LongAdder();
    private final LongAdder failed = new LongAdder();

    /**
     * Counts a readable notification of a managed bucket.
     */
    void event() {
        events.increment();
    }

    /**
     * Counts a downloaded body.
     */
    void fetched() {
        fetched.increment();
    }

    /**
     * Counts a prefetched body accepted by the diff.
     */
    void used() {
        used.increment();
    }

    /**
     * Counts an event that cannot have changed the body.
     */
    void skipped() {
        skipped.increment();
    }

    /**
     * Counts a removed object notification.
     */
    void removed() {
        removed.increment();
    }

    /**
     * Counts a failed download.
     */
    void failed() {
        failed.increment();
    }

    /**
     * Logs and resets the counters of the last test.
     *
     * @param connection connection name used in the log message
     */
    void log(String connection) {
        long eventCount = events.sumThenReset();
        long fetchedCount = fetched.sumThenReset();
        long usedCount = used.sumThenReset();
        long skippedCount = skipped.sumThenReset();
        long removedCount = removed.sumThenReset();
        long failedCount = failed.sumThenReset();
        if (log.isDebugEnabled()) {
            log.debug("S3 object prefetch stats for connection '{}': events={}, fetched={}, used={}, "
                            + "skipped={}, removed={}, failed={}", connection, eventCount, fetchedCount,
                    usedCount, skippedCount, removedCount, failedCount);
        }
    }
}
