package io.github.dimkich.integration.testing.s3;

import lombok.Data;

/**
 * Typed object used by the S3 serde tests: verifies that a content body can be deserialized into
 * an application class and compared field by field.
 */
@Data
public class TypedOrder {

    private String id;
    private String customerName;
    private Double total;
}
