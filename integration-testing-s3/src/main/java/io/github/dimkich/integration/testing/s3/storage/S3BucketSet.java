package io.github.dimkich.integration.testing.s3.storage;

import java.util.Collection;
import java.util.Set;

/**
 * Managed buckets of one S3 connection.
 * <p>
 * The interface is the seam between the two bucket policies: a connection with configured buckets
 * manages exactly those buckets, while a connection without buckets discovers every visible
 * bucket. The policy is chosen once by {@code S3BeanFactory}, so callers do not branch on the mode.
 */
public interface S3BucketSet {

    /**
     * Returns the managed bucket names.
     *
     * @return bucket names used for listing and clearing
     */
    Collection<String> list();

    /**
     * Ensures that a bucket written by an init exists.
     *
     * @param bucket target bucket
     */
    void ensureTarget(String bucket);

    /**
     * Ensures the buckets an init declares and the buckets the connection always manages.
     * <p>
     * A configured connection rejects a declared bucket outside its list; a discovered
     * connection creates every declared bucket. Missing managed buckets are created.
     *
     * @param declared buckets declared by the init
     * @param existing buckets that already exist
     * @return created buckets
     */
    Set<String> ensurePresent(Set<String> declared, Set<String> existing);

    /**
     * Returns the existing buckets that are absent from the declaration and must be removed by a
     * full apply. A configured connection never removes its buckets.
     *
     * @param declared buckets declared by the init
     * @param existing buckets that already exist
     * @return buckets to remove
     */
    Set<String> unexpectedBuckets(Set<String> declared, Set<String> existing);
}
