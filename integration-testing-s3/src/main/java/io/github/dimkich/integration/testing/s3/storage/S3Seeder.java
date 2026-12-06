package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.initialization.S3SeedObject;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reconciles the managed buckets with an {@code S3StorageInit} declaration.
 * <p>
 * The declaration is authoritative: the seeder uploads missing or changed objects, deletes objects
 * absent from the declaration, creates declared buckets and removes undeclared discovered buckets.
 * An additive apply only uploads the declared objects and ensures the declared buckets. The seeder
 * reads the current objects and buckets from the shared {@link S3ObjectCache}, records its own
 * uploads, deletions and bucket changes there and returns them, so the caller can refresh its
 * snapshot without another listing or download.
 * <p>
 * The seeder resolves the declaration into an {@link S3SeedPlan} once and delegates the actual
 * uploads to {@link S3SeedWriter}. This class only coordinates the plan, buckets and the work.
 */
@Slf4j
@RequiredArgsConstructor
public class S3Seeder {

    private final S3ConnectionProperties connection;
    private final S3Repository repository;
    private final S3BucketSet buckets;
    private final S3ObjectCache cache;
    private final S3SeedWriter writer;

    /**
     * Applies a seed set to the connection.
     *
     * @param removeUnexpected whether objects and buckets absent from the declaration are deleted
     * @param bucketNames      buckets declared by the init, including empty ones; {@code null}
     *                         means the connection default
     * @param seeds            objects that must be present
     * @return {@code true} when objects or buckets changed
     * @throws Exception when S3 or the serde fails
     */
    public boolean apply(boolean removeUnexpected, Set<String> bucketNames,
                         Map<S3ObjectId, S3SeedObject> seeds) throws Exception {
        if (false == removeUnexpected
                && (null == bucketNames || bucketNames.isEmpty())
                && seeds.isEmpty()) {
            return false;
        }
        S3SeedPlan plan = S3SeedPlan.of(connection, bucketNames, seeds);
        Set<String> createdBuckets = buckets.ensurePresent(plan.buckets(), cache.existingBuckets());
        createdBuckets.forEach(cache::addBucket);

        Set<S3ObjectId> deleted = Set.of();
        Set<String> removedBuckets = Set.of();
        if (removeUnexpected) {
            deleted = deleteUnexpected(plan.objects().keySet());
            cache.removeAll(deleted);
            removedBuckets = buckets.unexpectedBuckets(plan.buckets(), cache.existingBuckets());
            for (String bucket : removedBuckets) {
                repository.removeBucket(bucket);
                cache.removeBucket(bucket);
            }
        }
        int uploaded = writer.writeAll(plan.objects());
        log.debug("S3 init applied: {} uploaded, {} deleted, {} buckets created, {} buckets removed, "
                        + "removeUnexpected={}", uploaded, deleted.size(), createdBuckets.size(),
                removedBuckets.size(), removeUnexpected);
        return 0 < uploaded || !deleted.isEmpty() || !createdBuckets.isEmpty() || !removedBuckets.isEmpty();
    }

    private Set<S3ObjectId> deleteUnexpected(Set<S3ObjectId> seeds) throws Exception {
        Set<S3ObjectId> unexpected = cache.unexpected(seeds);
        if (unexpected.isEmpty()) {
            return unexpected;
        }
        Map<String, List<String>> byBucket = new LinkedHashMap<>();
        for (S3ObjectId id : unexpected) {
            byBucket.computeIfAbsent(id.bucket(), bucket -> new ArrayList<>()).add(id.key());
        }
        for (Map.Entry<String, List<String>> entry : byBucket.entrySet()) {
            repository.delete(entry.getKey(), entry.getValue());
        }
        return unexpected;
    }
}
