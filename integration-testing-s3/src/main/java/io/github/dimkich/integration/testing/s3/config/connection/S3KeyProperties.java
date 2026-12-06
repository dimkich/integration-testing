package io.github.dimkich.integration.testing.s3.config.connection;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Settings of one object key pattern: serde of the content plus the processing rules that apply
 * to matching objects.
 * <p>
 * Serde fields inherit the connection {@code content}, excluded fields are added to the
 * connection-level set.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class S3KeyProperties extends StandardSerdeProperties {

    /** Fields excluded from the content before comparison, added to the connection-level ones. */
    private Set<String> excludedFields = new LinkedHashSet<>();
}
