package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.util.S3Etags;
import io.minio.messages.Event;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interprets MinIO bucket notifications for the prefetcher.
 * <p>
 * Events of unmanaged buckets and events that cannot have changed a body are skipped. A
 * notification caused by the framework's own upload is recognized by the {@link #expect} marker,
 * so the seed body is not downloaded again. Accepted creations are submitted to the worker;
 * removals drop pending and completed bodies.
 */
@RequiredArgsConstructor
public class S3PrefetchEvents {

    private final S3ConnectionProperties connection;
    private final S3PrefetchWorker worker;
    private final S3PrefetchStats stats;
    private final Map<S3ObjectId, S3ObjectMeta> expectedWrites = new ConcurrentHashMap<>();

    /**
     * Processes one notification event.
     *
     * @param event notification event
     */
    void onEvent(Event event) {
        if (null == event.eventType()) {
            return;
        }
        String eventName = event.eventType().toString();
        String bucket = event.bucketName();
        String key = event.objectName();
        if (null == bucket || null == key || key.isEmpty()) {
            return;
        }
        Set<String> managedBuckets = managedBuckets();
        if (null != managedBuckets && false == managedBuckets.contains(bucket)) {
            return;
        }
        stats.event();
        S3ObjectId id = new S3ObjectId(bucket, key);
        if (eventName.startsWith("s3:ObjectRemoved")) {
            onRemoved(id);
            return;
        }
        if (eventName.startsWith("s3:ObjectCreated")) {
            onCreated(id, event);
        }
    }

    /**
     * Marks an object written by the test framework itself. The matching notification is ignored
     * because the seeder already has the body in memory.
     *
     * @param id   object identity
     * @param meta metadata of the body being written
     */
    void expect(S3ObjectId id, S3ObjectMeta meta) {
        expectedWrites.put(id, meta);
    }

    /**
     * Clears the self-write markers of the previous test.
     */
    void clear() {
        expectedWrites.clear();
    }

    private Set<String> managedBuckets() {
        return connection.isScanMode() ? null : connection.getBuckets();
    }

    private void onRemoved(S3ObjectId id) {
        worker.remove(id);
        stats.removed();
    }

    private void onCreated(S3ObjectId id, Event event) {
        long size = event.objectSize();
        String etag = S3Etags.normalize(event.etag());
        S3ObjectMeta expected = expectedWrites.get(id);
        if (null != expected && null != etag && expected.sameVersion(size, etag)) {
            expectedWrites.remove(id);
            stats.skipped();
            return;
        }
        if (worker.isBaseline(id, size, etag)) {
            stats.skipped();
            return;
        }
        worker.submit(id, new S3ObjectMeta(size, etag, null));
    }
}
