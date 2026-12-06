package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.storage.S3ObjectPrefetcher;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * MinIO implementation of the best-effort body prefetcher.
 * <p>
 * The facade composes four small collaborators: the notification stream, the event interpreter,
 * the download worker and the diagnostic counters. It owns only their lifecycle and the dedicated
 * client. The authoritative state is still the recursive listing performed by the cache: a lost
 * event, an unavailable listener or a failed download only means that the body is not warmed, and
 * the diff downloads it as usual.
 * <p>
 * The listener is MinIO specific. It is used for an embedded MinIO container and for an external
 * endpoint that explicitly enables prefetch; every other connection receives the no-op
 * implementation.
 */
@Slf4j
@RequiredArgsConstructor
public class MinioObjectPrefetcher implements S3ObjectPrefetcher {

    private final String name;
    private final MinioClient client;
    private final S3NotificationListener listener;
    private final S3PrefetchEvents events;
    private final S3PrefetchWorker worker;
    private final S3PrefetchStats stats;
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean clientClosed = new AtomicBoolean();

    @Override
    public boolean start() {
        if (false == started.compareAndSet(false, true)) {
            return false;
        }
        worker.start();
        if (false == listener.start()) {
            worker.stop();
            return false;
        }
        return true;
    }

    @Override
    public void stop() {
        listener.requestStop();
        closeClient();
        listener.stop();
        worker.stop();
    }

    @Override
    public void updateBaseline(Map<S3ObjectId, S3ObjectMeta> baseline) {
        worker.updateBaseline(baseline);
    }

    @Override
    public S3ObjectBody take(S3ObjectId id, S3ObjectMeta meta) {
        return worker.take(id, meta);
    }

    @Override
    public void expect(S3ObjectId id, S3ObjectMeta meta) {
        events.expect(id, meta);
    }

    @Override
    public void clear() {
        events.clear();
        worker.clear();
    }

    @Override
    public void logStats() {
        stats.log(name);
    }

    private void closeClient() {
        if (false == clientClosed.compareAndSet(false, true)) {
            return;
        }
        try {
            client.close();
        } catch (Exception e) {
            log.debug("Failed to close S3 object prefetch client for connection '{}': {}",
                    name, e.getMessage());
        }
    }
}
