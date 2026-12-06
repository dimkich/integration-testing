package io.github.dimkich.integration.testing.s3.config.connection;

import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Settings of one logical S3 connection, bound from
 * {@code integration.testing.s3.connections.<name>.*}.
 * <p>
 * A connection starts its own container by default, using the MinIO preset; a {@code container}
 * block overrides the container settings or disables it, and takes precedence over {@code host}.
 * Without the block, a configured {@code host} declares an external S3 endpoint. The connection
 * name is also the storage name used in {@code <diff storage="...">} and
 * {@code <init name="...">}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class S3ConnectionProperties extends S3ConnectionBaseProperties {

    /** Bucket used when a seed entry does not define one. */
    private String defaultBucket;

    /**
     * Default serde of the object content. Key-specific overrides inherit the fields they do not
     * set from this configuration.
     * <p>
     * A codec configured by a fully qualified class name ({@code type}) is instantiated once per
     * direction, so a stateful codec must be configured by {@code bean-ref}. S3 resolves codecs
     * with the standard {@link TestSerdeContext}; a codec with a custom context has to support the
     * context-free methods.
     */
    private StandardSerdeProperties content;

    /**
     * Settings by object key pattern: serde of the content and excluded fields. A pattern is
     * either bucket-qualified ({@code bucket/key-prefix}) or a bare key prefix. Bucket-qualified
     * patterns take precedence over bare ones; the longest matching prefix wins. In YAML, a
     * pattern containing slashes is quoted in bracket notation, for example
     * {@code "[in/orders/]"}.
     */
    private Map<String, S3KeyProperties> keys = new LinkedHashMap<>();

    /** Dot-separated fields excluded from the content before comparison. */
    private Set<String> excludedFields = new LinkedHashSet<>();

    /**
     * Normalizes the connection, merges the global defaults and validates the result.
     *
     * @param name     connection name used in error messages
     * @param defaults global module settings
     * @param merger   property inheritance merger
     * @throws IllegalArgumentException when the serde configuration is invalid
     * @throws IllegalStateException    when the connection is inconsistent
     */
    public void prepare(String name, S3Properties defaults, PropertyInheritanceMerger merger) {
        if (getBuckets() == null) {
            setBuckets(new LinkedHashSet<>());
        }
        if (excludedFields == null) {
            excludedFields = new LinkedHashSet<>();
        }
        if (keys == null) {
            keys = new LinkedHashMap<>();
        }
        if (content == null) {
            content = new StandardSerdeProperties();
        }
        if (!isScanMode() && StringUtils.hasText(defaultBucket) && !getBuckets().contains(defaultBucket)) {
            throw new IllegalStateException("S3 connection '" + name + "' default-bucket '" + defaultBucket
                    + "' is not declared in buckets " + getBuckets());
        }
        merger.merge(this, defaults);
        SerdeRoleCollector.validate(content, "connections[" + name + "].content");
        keys.replaceAll((pattern, props) -> {
            if (!StringUtils.hasText(pattern)) {
                throw new IllegalStateException("S3 content key pattern must not be blank");
            }
            S3KeyProperties target = props == null ? new S3KeyProperties() : props;
            merger.merge(target, content);
            merger.merge(target, this);
            SerdeRoleCollector.validate(target, "connections[" + name + "].keys[" + pattern + "]");
            return target;
        });
        if (!isContainerized()) {
            validateExternal(name);
        }
    }

    /**
     * Resolves the bucket of a seed entry: an explicit value wins, then {@link #defaultBucket},
     * then the first configured bucket.
     *
     * @param bucket explicit bucket, may be {@code null}
     * @return resolved bucket name
     * @throws IllegalStateException when no bucket can be resolved
     */
    public String resolveBucket(String bucket) {
        if (StringUtils.hasText(bucket)) {
            return bucket;
        }
        if (StringUtils.hasText(defaultBucket)) {
            return defaultBucket;
        }
        Set<String> buckets = getBuckets();
        if (buckets != null && !buckets.isEmpty()) {
            return buckets.iterator().next();
        }
        throw new IllegalStateException("S3 bucket is not specified and the connection buckets are empty "
                + "(auto-discovery mode): set bucket on the object or default-bucket");
    }
}
