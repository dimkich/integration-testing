package io.github.dimkich.integration.testing.s3.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/**
 * One object of an S3 bucket as it is kept in the current-state mirror and compared by the diff
 * engine.
 * <p>
 * {@link #data} is the deserialized content, not raw bytes: the serde subsystem decides whether
 * it is a string, a map, a POJO or a binary marker. {@link #meta} carries the size and ETag used
 * to detect changes before any content is downloaded.
 * <p>
 * Instances are immutable: the storage replaces an entry instead of mutating it, so snapshots can
 * share entries without a defensive copy of the body.
 */
@Getter
@ToString
@RequiredArgsConstructor
public class S3ObjectEntry {

    /** Version metadata of the object. */
    private final S3ObjectMeta meta;

    /** Deserialized content, or {@code null} when the content is not kept. */
    private final Object data;

    /**
     * Returns the object ETag without quotes.
     *
     * @return object ETag
     */
    public String getEtag() {
        return meta.etag();
    }

    /**
     * Returns the content type returned by S3.
     *
     * @return content type, may be {@code null}
     */
    public String getContentType() {
        return meta.contentType();
    }

    /**
     * Returns whether this entry describes the same object version as the listing metadata.
     * <p>
     * A matching size and ETag mean the body did not change since the entry was loaded, so the
     * snapshot does not download it again.
     *
     * @param meta metadata from a listing
     * @return {@code true} when the cached body is still current
     */
    public boolean isSameVersion(S3ObjectMeta meta) {
        return this.meta.sameVersion(meta);
    }

    /**
     * Returns whether both entries describe the same object version: size, ETag and content type
     * are equal. The diff engine uses this rule to skip the body of an unchanged object.
     *
     * @param other entry to compare with
     * @return {@code true} when both entries describe the same version
     */
    public boolean isSameVersion(S3ObjectEntry other) {
        return meta.equals(other.meta);
    }

    /**
     * Returns a copy of this entry with another content type. The body and version metadata stay
     * the same, so a content-type-only change needs no object download.
     *
     * @param contentType new content type, may be {@code null}
     * @return copy with the new content type
     */
    public S3ObjectEntry withContentType(String contentType) {
        return new S3ObjectEntry(new S3ObjectMeta(meta.size(), meta.etag(), contentType), data);
    }
}
