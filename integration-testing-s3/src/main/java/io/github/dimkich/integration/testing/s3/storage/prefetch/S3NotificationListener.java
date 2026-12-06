package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.minio.CloseableIterator;
import io.minio.ListenBucketNotificationArgs;
import io.minio.MinioClient;
import io.minio.Result;
import io.minio.messages.Event;
import io.minio.messages.NotificationRecords;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns the MinIO notification stream and its daemon thread.
 * <p>
 * The listener only reads notifications and forwards them; event interpretation belongs to
 * {@link S3PrefetchEvents}. When the stream ends unexpectedly, the listener stops itself and the
 * download worker, so no prefetch work outlives the notification stream.
 */
@Slf4j
@RequiredArgsConstructor
public class S3NotificationListener {

    private static final String[] EVENT_NAMES = {
            "s3:ObjectCreated:*",
            "s3:ObjectRemoved:*"
    };

    private final String name;
    private final MinioClient client;
    private final S3PrefetchEvents events;
    private final S3PrefetchWorker worker;
    private final AtomicBoolean running = new AtomicBoolean();

    private volatile CloseableIterator<Result<NotificationRecords>> iterator;
    private volatile Thread thread;

    /**
     * Opens the notification stream and starts the listener thread once.
     *
     * @return {@code true} when the stream was opened by this call
     */
    boolean start() {
        running.set(true);
        try {
            iterator = client.listenBucketNotification(ListenBucketNotificationArgs.builder()
                    .events(EVENT_NAMES)
                    .build());
        } catch (Exception e) {
            running.set(false);
            log.info("S3 object prefetch is disabled for connection '{}': {}", name, e.getMessage());
            return false;
        }
        if (null == iterator) {
            running.set(false);
            return false;
        }
        thread = S3PrefetchThreads.start("s3-prefetch-" + name, this::listen);
        log.debug("S3 object prefetch started for connection '{}'", name);
        return true;
    }

    /**
     * Prevents new events from being read. The client can then cancel a blocked stream without
     * racing the listener thread.
     */
    void requestStop() {
        running.set(false);
        S3PrefetchThreads.interrupt(thread);
    }

    /**
     * Stops the listener and releases the notification stream. The stream is closed only after the
     * listener thread has finished, so a read and a close never race on the same HTTP response.
     */
    void stop() {
        requestStop();
        S3PrefetchThreads.join(thread);
        if (null == thread || false == thread.isAlive()) {
            closeIterator();
        }
    }

    private void listen() {
        CloseableIterator<Result<NotificationRecords>> current = iterator;
        if (null == current) {
            return;
        }
        try {
            while (running.get() && current.hasNext()) {
                Result<NotificationRecords> result = current.next();
                NotificationRecords records;
                try {
                    records = result.get();
                } catch (Exception e) {
                    log.debug("S3 object prefetch ignored an unreadable notification for connection '{}': {}",
                            name, e.getMessage());
                    continue;
                }
                if (null == records) {
                    continue;
                }
                List<Event> eventList = records.events();
                if (null == eventList) {
                    continue;
                }
                for (Event event : eventList) {
                    events.onEvent(event);
                }
            }
        } catch (Exception e) {
            if (running.get()) {
                log.debug("S3 object prefetch listener stopped for connection '{}': {}", name, e.getMessage());
            }
        } finally {
            if (running.getAndSet(false)) {
                closeIterator();
                worker.stop();
                log.info("S3 object prefetch stopped for connection '{}'", name);
            }
        }
    }

    private void closeIterator() {
        CloseableIterator<Result<NotificationRecords>> current = iterator;
        iterator = null;
        if (null == current) {
            return;
        }
        try {
            current.close();
        } catch (IOException e) {
            log.debug("Failed to close S3 object prefetch listener for connection '{}': {}",
                    name, e.getMessage());
        }
    }
}
