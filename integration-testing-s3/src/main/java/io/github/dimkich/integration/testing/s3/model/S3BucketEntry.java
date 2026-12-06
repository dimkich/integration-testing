package io.github.dimkich.integration.testing.s3.model;

/**
 * Existence of one managed S3 bucket in the snapshot.
 * <p>
 * The snapshot key is distinct from every object key: an object is keyed by {@code bucket/key},
 * while a bucket entry is keyed by {@code bucket:<name>}. Bucket names cannot contain a colon, so
 * the two key spaces never collide.
 *
 * @param name bucket name
 */
public record S3BucketEntry(String name) {

    /**
     * Returns the snapshot key of a bucket.
     *
     * @param bucket bucket name
     * @return display key
     */
    public static String displayKey(String bucket) {
        return "bucket:" + bucket;
    }
}
