package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.storage.S3Repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Downloads prefetched bodies on one worker thread.
 * <p>
 * The worker coalesces repeated changes of the same object: the pending map holds the latest
 * event metadata, and a queued key is downloaded once for the latest state visible at that moment.
 * A later event queues the key again. Matching downloads are exposed as in-flight tasks, so the
 * diff can await one instead of issuing a duplicate request.
 * <p>
 * The version baseline belongs to the worker because it decides whether an event can still change
 * the body. The authoritative listing remains in {@code S3ObjectCache}.
 */
@Slf4j
@RequiredArgsConstructor
public class S3PrefetchWorker {

    private final String name;
    private final S3Repository repository;
    private final S3PrefetchStats stats;

    private final Map<S3ObjectId, S3ObjectMeta> pending = new ConcurrentHashMap<>();
    private final Map<S3ObjectId, PrefetchTask> tasks = new ConcurrentHashMap<>();
    private final Map<S3ObjectId, S3ObjectBody> prefetched = new ConcurrentHashMap<>();
    private final BlockingQueue<S3ObjectId> queue = new LinkedBlockingQueue<>();
    private final AtomicBoolean running = new AtomicBoolean();

    private volatile Map<S3ObjectId, S3ObjectMeta> baseline = Map.of();
    private volatile Thread thread;

    /**
     * Starts the download thread once.
     */
    void start() {
        running.set(true);
        thread = S3PrefetchThreads.start("s3-prefetch-" + name + "-worker", this::work);
    }

    /**
     * Stops the worker, completes the in-flight tasks exceptionally and drops all pending work.
     */
    void stop() {
        running.set(false);
        S3PrefetchThreads.interrupt(thread);
        IllegalStateException stopped = new IllegalStateException("S3 object prefetch stopped");
        for (PrefetchTask task : tasks.values()) {
            task.future().completeExceptionally(stopped);
        }
        S3PrefetchThreads.join(thread);
        clear();
    }

    /**
     * Queues an object version for download. A repeated event keeps only the latest metadata.
     *
     * @param id   object identity
     * @param meta metadata reported by the notification
     */
    void submit(S3ObjectId id, S3ObjectMeta meta) {
        if (null == pending.put(id, meta)) {
            queue.add(id);
        }
    }

    /**
     * Drops a pending or already downloaded body of a removed object.
     *
     * @param id object identity
     */
    void remove(S3ObjectId id) {
        pending.remove(id);
        prefetched.remove(id);
    }

    /**
     * Takes a prefetched body when it still describes the listed object version. If the matching
     * download is still in progress, waits for it instead of letting the diff issue a duplicate
     * request.
     *
     * @param id   object identity
     * @param meta metadata from the authoritative listing
     * @return matching body, or {@code null} when no usable body was prefetched
     */
    S3ObjectBody take(S3ObjectId id, S3ObjectMeta meta) {
        S3ObjectBody body = prefetched.remove(id);
        if (null != body) {
            return use(body, meta);
        }
        PrefetchTask task = tasks.get(id);
        if (null == task || false == task.meta().sameVersion(meta)) {
            return null;
        }
        try {
            body = task.future().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
        return use(body, meta);
    }

    /**
     * Replaces the baseline used to skip events that cannot have changed the body.
     *
     * @param metadata current metadata of every mirrored object
     */
    void updateBaseline(Map<S3ObjectId, S3ObjectMeta> metadata) {
        baseline = metadata;
    }

    /**
     * Returns whether the object version already matches the last listing.
     *
     * @param id   object identity
     * @param size event object size
     * @param etag event ETag without quotes
     * @return {@code true} when the event cannot have changed the body
     */
    boolean isBaseline(S3ObjectId id, long size, String etag) {
        S3ObjectMeta current = baseline.get(id);
        return null != current && null != etag && current.sameVersion(size, etag);
    }

    /**
     * Drops all pending and completed prefetches.
     */
    void clear() {
        prefetched.clear();
        pending.clear();
        queue.clear();
        tasks.clear();
    }

    private void work() {
        while (running.get()) {
            S3ObjectId id;
            try {
                id = queue.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            S3ObjectMeta meta = pending.remove(id);
            if (null == meta || false == running.get()) {
                continue;
            }
            if (isBaseline(id, meta.size(), meta.etag())) {
                stats.skipped();
                continue;
            }
            download(id, meta);
        }
    }

    private void download(S3ObjectId id, S3ObjectMeta meta) {
        PrefetchTask task = new PrefetchTask(meta, new CompletableFuture<>());
        tasks.put(id, task);
        try {
            S3ObjectBody body = repository.getContent(id, meta);
            task.future().complete(body);
            if (running.get()) {
                prefetched.put(id, body);
            }
            stats.fetched();
        } catch (Exception e) {
            task.future().completeExceptionally(e);
            prefetched.remove(id);
            stats.failed();
            log.debug("S3 object prefetch failed for {}/{}: {}", id.bucket(), id.key(),
                    e.getMessage());
        } finally {
            tasks.remove(id, task);
        }
    }

    private S3ObjectBody use(S3ObjectBody body, S3ObjectMeta meta) {
        if (null == body || false == body.isSameVersion(meta)) {
            return null;
        }
        stats.used();
        return body;
    }

    /** One in-flight body download that the diff may await instead of issuing a duplicate GET. */
    private record PrefetchTask(S3ObjectMeta meta, CompletableFuture<S3ObjectBody> future) {
    }
}
