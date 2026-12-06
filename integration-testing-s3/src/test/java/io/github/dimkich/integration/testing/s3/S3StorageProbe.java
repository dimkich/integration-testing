package io.github.dimkich.integration.testing.s3;

import io.github.dimkich.integration.testing.s3.initialization.S3SeedContent;
import io.github.dimkich.integration.testing.s3.initialization.S3SeedObject;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import io.minio.MinioClient;
import io.minio.RemoveBucketArgs;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Set;

/**
 * Test probe of the framework S3 storage and its client.
 * <p>
 * An XML case cannot expect an exception from the regular test lifecycle, and a part applies its
 * init additively, so the probe invokes the storage operation itself. The failed operation leaves
 * the cache in its real post-failure state, so the following case verifies that the next
 * synchronization recovers.
 */
@RequiredArgsConstructor
public class S3StorageProbe {

    private final S3DataStorage storage;
    private final MinioClient client;

    /**
     * Synchronizes the storage through the regular diff path.
     *
     * @return {@code ok}, or the simple name of the failure
     */
    public String synchronize() {
        try {
            storage.getDiff();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a full init that keeps only {@code test-bucket} and removes every unexpected object.
     *
     * @return {@code ok}, or the simple name of the failure
     */
    public String applyCleanInit() {
        try {
            storage.applyInit(Set.of("test-bucket"), Map.of(), true);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Reproduces a bucket deleted after the authoritative listing: the cache still reports the
     * bucket as existing, so the seed upload has to re-create it and retry.
     *
     * @param bucket  managed bucket name
     * @param key     object key
     * @param content text body
     * @return {@code ok}, or the simple name of the failure
     */
    public String seedIntoDeletedBucket(String bucket, String key, String content) {
        try {
            storage.applyInit(Set.of(bucket), Map.of(), false);
            client.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
            S3SeedObject seed = new S3SeedObject();
            seed.setKey(key);
            seed.setContent(new S3SeedContent(content));
            storage.applyInit(Set.of(bucket), Map.of(new S3ObjectId(bucket, key), seed), false);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }
}
