package io.github.dimkich.integration.testing.s3.storage;

import lombok.RequiredArgsConstructor;

import java.util.Collection;
import java.util.Set;

/**
 * Bucket set declared by the connection: exactly the configured buckets are managed. A declaration
 * may only reference these buckets, and a missing configured bucket is restored even when the init
 * declares no objects.
 */
@RequiredArgsConstructor
public class ConfiguredBuckets implements S3BucketSet {

    private final String name;
    private final Set<String> buckets;
    private final S3BucketCreator creator;

    @Override
    public Collection<String> list() {
        return buckets;
    }

    @Override
    public void ensureTarget(String bucket) {
        if (!buckets.contains(bucket)) {
            throw new IllegalStateException("S3 bucket '" + bucket
                    + "' is not declared in the connection bucket list");
        }
        creator.create(bucket);
    }

    @Override
    public Set<String> ensurePresent(Set<String> declared, Set<String> existing) {
        for (String bucket : declared) {
            if (!buckets.contains(bucket)) {
                throw new IllegalStateException("S3 connection '" + name + "': bucket '" + bucket
                        + "' is not declared in the connection bucket list " + buckets);
            }
        }
        return creator.createMissing(buckets, existing);
    }

    @Override
    public Set<String> unexpectedBuckets(Set<String> declared, Set<String> existing) {
        return Set.of();
    }
}
