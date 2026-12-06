package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.util.S3Errors;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.errors.ErrorResponseException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Creates S3 buckets.
 * <p>
 * The startup path checks whether a configured bucket exists and creates it, retrying while a
 * starting MinIO server reports a transient 503 or a server-not-initialized error. The
 * known-missing path creates a bucket with one request, because the caller has already proved
 * that the bucket does not exist.
 */
@Slf4j
@RequiredArgsConstructor
public class S3BucketCreator {

    private static final int SERVER_READY_ATTEMPTS = 20;
    private static final long SERVER_READY_DELAY_MILLIS = 250;

    private final String name;
    private final MinioClient client;

    /**
     * Creates the given buckets when they do not exist yet.
     *
     * @param buckets bucket names
     */
    public void ensure(Collection<String> buckets) {
        for (String bucket : buckets) {
            ensure(bucket);
        }
    }

    /**
     * Creates the bucket when it does not exist yet. While the server is starting, the creation is
     * retried; a server that does not become ready fails the test setup.
     *
     * @param bucket bucket name
     * @throws IllegalStateException when the bucket cannot be created
     */
    public void ensure(String bucket) {
        for (int attempt = 1; ; attempt++) {
            try {
                if (client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                    return;
                }
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("Created S3 bucket '{}' for connection '{}'", bucket, name);
                return;
            } catch (Exception e) {
                if (attempt < SERVER_READY_ATTEMPTS && S3Errors.isServerStarting(e)) {
                    log.debug("S3 server is not ready yet, retrying bucket '{}' for connection '{}' (attempt {})",
                            bucket, name, attempt);
                    sleepBeforeRetry(bucket, e);
                    continue;
                }
                throw new IllegalStateException("Cannot create S3 bucket " + bucket, e);
            }
        }
    }

    /**
     * Creates the given buckets that are not present yet.
     *
     * @param buckets  bucket names to ensure
     * @param existing buckets that already exist
     * @return created buckets in the iteration order of {@code buckets}
     * @throws IllegalStateException when a bucket cannot be created
     */
    Set<String> createMissing(Collection<String> buckets, Set<String> existing) {
        Set<String> created = new LinkedHashSet<>();
        for (String bucket : buckets) {
            if (!existing.contains(bucket)) {
                create(bucket);
                created.add(bucket);
            }
        }
        return created;
    }

    /**
     * Creates a bucket that is known to be missing.
     * <p>
     * The bucket is created with one request, without a preceding existence check: callers invoke
     * this method only after a listing or an upload proved that the bucket does not exist. A bucket
     * created concurrently is accepted, because the create request then fails with
     * {@code BucketAlreadyOwnedByYou}. A starting server is not retried here: the caller has
     * already communicated with S3 successfully, so the server is ready.
     *
     * @param bucket bucket name
     * @throws IllegalStateException when the bucket cannot be created
     */
    public void create(String bucket) {
        try {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("Created S3 bucket '{}' for connection '{}'", bucket, name);
        } catch (ErrorResponseException e) {
            if (S3Errors.isBucketAlreadyOwnedByYou(e)) {
                log.debug("S3 bucket '{}' was created concurrently for connection '{}'", bucket, name);
                return;
            }
            throw new IllegalStateException("Cannot create S3 bucket " + bucket, e);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot create S3 bucket " + bucket, e);
        }
    }

    private void sleepBeforeRetry(String bucket, Exception failure) {
        try {
            TimeUnit.MILLISECONDS.sleep(SERVER_READY_DELAY_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for S3 bucket " + bucket, failure);
        }
    }
}
