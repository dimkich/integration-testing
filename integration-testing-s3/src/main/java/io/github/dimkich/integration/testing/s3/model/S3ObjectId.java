package io.github.dimkich.integration.testing.s3.model;

/**
 * Identity of an S3 object: bucket and key.
 * <p>
 * The record is used as a map key instead of a concatenated {@code bucket/key} string, so the
 * display form is defined in one place.
 */
public record S3ObjectId(String bucket, String key) {

    /**
     * Returns the key used by the snapshot diff and logs: {@code bucket/key}.
     *
     * @return display key
     */
    public String displayKey() {
        return bucket + "/" + key;
    }
}
