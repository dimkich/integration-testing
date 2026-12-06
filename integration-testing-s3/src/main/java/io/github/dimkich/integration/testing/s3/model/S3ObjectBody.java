package io.github.dimkich.integration.testing.s3.model;

/**
 * Raw body of one S3 object read by the background prefetcher.
 * <p>
 * The body is kept as bytes, not as deserialized content: the prefetcher only downloads objects,
 * while deserialization stays on the test thread where the mirror is updated. This keeps the
 * prefetcher independent of the serde registry and avoids concurrent codec creation.
 * <p>
 * The metadata in the body comes from the {@code GET} response. It is used to prove that the body
 * still matches the version reported by the authoritative listing before the mirror accepts it.
 *
 * @param size        object size in bytes
 * @param etag        object ETag without quotes
 * @param contentType content type returned by S3, may be {@code null}
 * @param bytes       raw object body
 */
public record S3ObjectBody(long size, String etag, String contentType, byte[] bytes) {

    /**
     * Returns whether the body describes the same object version as the listing metadata.
     *
     * @param meta metadata from a listing
     * @return {@code true} when size and ETag match
     */
    public boolean isSameVersion(S3ObjectMeta meta) {
        return meta.sameVersion(size, etag);
    }
}
