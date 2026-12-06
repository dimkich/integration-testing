package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;

import java.util.Set;

/**
 * Matched key configuration of one object.
 * <p>
 * The id keeps equal configurations of different patterns apart in the codec cache. Content and
 * excluded fields are owned by the connection configuration and are not copied.
 *
 * @param id             configuration identifier
 * @param content        serde settings of the matched pattern
 * @param excludedFields fields excluded from the content
 */
record S3KeyConfig(int id, StandardSerdeProperties content, Set<String> excludedFields) {
}
