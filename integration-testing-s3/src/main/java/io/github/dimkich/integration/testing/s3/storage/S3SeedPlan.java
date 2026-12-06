package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.initialization.S3SeedObject;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Resolved init declaration of one connection.
 * <p>
 * Bucket names and object identities are normalized with the connection default bucket, so the
 * seeder works with concrete identities and does not repeat the resolution for every step.
 *
 * @param buckets buckets declared by the init, including empty groups
 * @param objects objects that must be present, by resolved identity
 */
record S3SeedPlan(Set<String> buckets, Map<S3ObjectId, S3SeedObject> objects) {

    /**
     * Resolves an init declaration for the given connection.
     *
     * @param connection  connection settings
     * @param bucketNames declared bucket names, may be {@code null}
     * @param seeds       declared objects
     * @return resolved plan
     * @throws IllegalArgumentException when an object key is empty
     */
    static S3SeedPlan of(S3ConnectionProperties connection, Set<String> bucketNames,
                         Map<S3ObjectId, S3SeedObject> seeds) {
        Set<String> declaredBuckets = new LinkedHashSet<>();
        if (null != bucketNames) {
            for (String bucketName : bucketNames) {
                declaredBuckets.add(connection.resolveBucket(bucketName));
            }
        }
        Map<S3ObjectId, S3SeedObject> indexed = new LinkedHashMap<>();
        for (Map.Entry<S3ObjectId, S3SeedObject> entry : seeds.entrySet()) {
            S3ObjectId id = entry.getKey();
            if (null == id.key() || id.key().isEmpty()) {
                throw new IllegalArgumentException("S3 seed object key must not be empty");
            }
            String bucket = connection.resolveBucket(id.bucket());
            S3ObjectId resolved = bucket.equals(id.bucket()) ? id : new S3ObjectId(bucket, id.key());
            indexed.put(resolved, entry.getValue());
            declaredBuckets.add(bucket);
        }
        return new S3SeedPlan(declaredBuckets, indexed);
    }
}
