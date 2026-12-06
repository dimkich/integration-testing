package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;

/**
 * Factory bean for the managed bucket policy of a connection.
 * <p>
 * A connection with configured buckets manages exactly those buckets; a connection without
 * buckets discovers every visible bucket. The policy is chosen once, when the connection bean is
 * created, so callers never branch on the mode.
 */
@RequiredArgsConstructor
public class S3BucketSetFactory {

    private final S3Properties properties;

    /**
     * Creates the managed bucket set of a connection.
     *
     * @param name    logical connection name
     * @param client  framework client of the connection
     * @param creator bucket creator of the connection
     * @return configured or discovered bucket set
     */
    public S3BucketSet createBucketSet(String name, MinioClient client, S3BucketCreator creator) {
        S3ConnectionProperties connection = properties.getConnection(name);
        if (connection.isScanMode()) {
            return new DiscoveredBuckets(name, client, creator);
        }
        return new ConfiguredBuckets(name, connection.getBuckets(), creator);
    }
}
