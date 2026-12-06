package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;

import java.util.Map;
import java.util.Set;

/**
 * One recursive listing of the managed buckets: objects by identity and the names of buckets
 * that actually exist.
 *
 * @param objects  objects of all listed buckets
 * @param buckets  existing buckets
 */
public record S3Listing(Map<S3ObjectId, S3ObjectMeta> objects, Set<String> buckets) {
}
