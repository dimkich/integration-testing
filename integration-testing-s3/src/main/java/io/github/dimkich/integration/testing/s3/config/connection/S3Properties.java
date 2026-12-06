package io.github.dimkich.integration.testing.s3.config.connection;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Configuration properties for S3-compatible storage testing, bound from
 * {@code integration.testing.s3.*}.
 * <p>
 * Every logical connection is declared under {@link #connections}; the connection name is also
 * the storage name used by the XML tests. A connection starts its own container by default, using
 * the MinIO preset; a {@code container} block overrides the container settings or disables it, and
 * takes precedence over {@code host}. Without the block, a configured {@code host} points the
 * connection to an external endpoint. The module opens its own S3 client for each connection
 * instead of borrowing an application client.
 * <p>
 * The global {@link #content}, {@link #keys} and {@link #excludedFields} settings are defaults
 * merged into every connection; a connection may override any of them.
 * <p>
 * When a connection has no buckets, the storage discovers every bucket visible to the credentials
 * with {@code ListBuckets} and manages them together. Otherwise, only the configured buckets are
 * listed, cleared and compared.
 */
@Data
@ConfigurationProperties(prefix = "integration.testing.s3", ignoreUnknownFields = false)
public class S3Properties {

    /** Prefix of the logical S3 connection map. */
    public static final String CONNECTIONS_PREFIX = "integration.testing.s3.connections";

    /** Default serde of the object content, merged into every connection. */
    private StandardSerdeProperties content;

    /**
     * Default settings by object key pattern (serde and excluded fields), merged into every
     * connection.
     */
    private Map<String, S3KeyProperties> keys = new LinkedHashMap<>();

    /** Default fields excluded from the content before comparison, merged into every connection. */
    private Set<String> excludedFields = new LinkedHashSet<>();

    /**
     * Logical connections keyed by the storage name. The map must not be empty: there is no
     * implicit connection.
     */
    private Map<String, S3ConnectionProperties> connections = new LinkedHashMap<>();

    @Setter(onMethod_ = @Autowired)
    private PropertyInheritanceMerger merger;

    /**
     * Normalizes the configuration, merges the global defaults into every connection and
     * validates the result.
     */
    @PostConstruct
    public void init() {
        if (content == null) {
            content = new StandardSerdeProperties();
        }
        if (keys == null) {
            keys = new LinkedHashMap<>();
        }
        if (excludedFields == null) {
            excludedFields = new LinkedHashSet<>();
        }
        if (connections == null) {
            connections = new LinkedHashMap<>();
        }
        connections.forEach((name, connection) -> {
            ConnectionNames.validate("S3", name);
            if (connection == null) {
                throw new IllegalStateException("S3 connection '" + name + "' must not be empty");
            }
            connection.prepare(name, this, merger);
        });
    }

    /**
     * Returns a prepared connection.
     *
     * @param name logical connection name
     * @return merged connection properties
     * @throws IllegalStateException when the connection is not configured
     */
    public S3ConnectionProperties getConnection(String name) {
        S3ConnectionProperties connection = connections == null ? null : connections.get(name);
        if (connection == null) {
            throw new IllegalStateException("S3 connection '" + name + "' is not configured");
        }
        return connection;
    }
}
