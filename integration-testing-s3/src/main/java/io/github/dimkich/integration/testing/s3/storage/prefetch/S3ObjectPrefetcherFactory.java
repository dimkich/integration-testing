package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.github.dimkich.integration.testing.s3.registry.S3ObjectRegistry;
import io.github.dimkich.integration.testing.s3.storage.S3ObjectPrefetcher;
import io.github.dimkich.integration.testing.s3.storage.S3Repository;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Factory bean for the best-effort object prefetcher of a connection.
 * <p>
 * Embedded MinIO enables prefetch by default; an external endpoint enables it explicitly. A
 * non-MinIO container preset never supports notifications, so it keeps the regular listing path
 * without any request. A client that cannot be created or a listener that is unavailable later
 * disables prefetch without failing the test context.
 */
@Slf4j
@RequiredArgsConstructor
public class S3ObjectPrefetcherFactory {

    private final S3Properties properties;

    /**
     * Creates the prefetcher of a connection.
     *
     * @param name    logical connection name
     * @param objects shared serde registry
     * @return prefetcher, never {@code null}
     */
    public S3ObjectPrefetcher createPrefetcher(String name, S3ObjectRegistry objects) {
        S3ConnectionProperties connection = properties.getConnection(name);
        if (false == connection.resolvePrefetch()) {
            if (Boolean.TRUE.equals(connection.getPrefetch())) {
                log.debug("S3 object prefetch is not supported for connection '{}'", name);
            }
            return new NoopObjectPrefetcher();
        }
        MinioClient client = null;
        try {
            client = connection.createClient();
            return createMinioPrefetcher(name, client, objects, connection);
        } catch (Exception e) {
            closeQuietly(client);
            log.debug("S3 object prefetch is disabled for connection '{}': {}", name, e.getMessage());
            return new NoopObjectPrefetcher();
        }
    }

    private S3ObjectPrefetcher createMinioPrefetcher(String name, MinioClient client,
                                                     S3ObjectRegistry objects,
                                                     S3ConnectionProperties connection) {
        S3Repository repository = new S3Repository(client, objects);
        S3PrefetchStats stats = new S3PrefetchStats();
        S3PrefetchWorker worker = new S3PrefetchWorker(name, repository, stats);
        S3PrefetchEvents events = new S3PrefetchEvents(connection, worker, stats);
        S3NotificationListener listener = new S3NotificationListener(name, client, events, worker);
        return new MinioObjectPrefetcher(name, client, listener, events, worker, stats);
    }

    private void closeQuietly(MinioClient client) {
        if (null == client) {
            return;
        }
        try {
            client.close();
        } catch (Exception e) {
            log.debug("Failed to close unused S3 prefetch client: {}", e.getMessage());
        }
    }
}
