package io.github.dimkich.integration.testing.s3.model;

import java.util.Objects;

/**
 * Metadata of one object returned by a recursive listing, keyed by {@link S3ObjectId}.
 * <p>
 * The body is not included: size and ETag are used to detect changes before any content is
 * downloaded. The content type comes from the MinIO listing metadata extension when the server
 * supports it; it is {@code null} for a listing that does not expose it.
 * <p>
 * The version comparison lives here, so an entry, a prefetched body and a notification all use
 * the same rule.
 */
public record S3ObjectMeta(long size, String etag, String contentType) {

    /**
     * Returns whether this metadata describes the same object version as another metadata.
     *
     * @param other metadata to compare with
     * @return {@code true} when size and ETag are equal
     */
    public boolean sameVersion(S3ObjectMeta other) {
        return sameVersion(other.size, other.etag);
    }

    /**
     * Returns whether this metadata describes the given size and ETag. A {@code null} ETag is
     * compared as a value; callers that require a notification ETag check it explicitly.
     *
     * @param size object size in bytes
     * @param etag object ETag without quotes, may be {@code null}
     * @return {@code true} when size and ETag are equal
     */
    public boolean sameVersion(long size, String etag) {
        return this.size == size && Objects.equals(this.etag, etag);
    }
}
