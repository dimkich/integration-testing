package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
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
 * Configuration properties for ZooKeeper integration testing, bound from
 * {@code integration.testing.zookeeper.*}.
 * <p>
 * Global settings are defaults for every named {@link ZookeeperConnectionProperties}. Connection
 * names are logical names configured under {@code integration.testing.zookeeper.connections}; the
 * name is also the storage name used in XML tests. Connections must be declared explicitly.
 * <p>
 * Nullable flags ({@code watchChanges}, path {@code ignore}) are intentionally boxed: an unset
 * value must inherit the next configuration level instead of overriding it with a primitive
 * default.
 */
@Data
@ConfigurationProperties(prefix = "integration.testing.zookeeper", ignoreUnknownFields = false)
public class ZookeeperProperties {

    @Setter(onMethod_ = @Autowired)
    private PropertyInheritanceMerger merger;

    @Setter(onMethod_ = @Autowired)
    private ZookeeperRootResolver rootResolver;

    /** Default connect string for every connection. */
    private String connectString;

    /** Default host for every connection. */
    private String host;

    /** Default client port for every connection. */
    private Integer port;

    /** Default authentication scheme. */
    private String authScheme;

    /** Default authentication data. */
    private String auth;

    /** Default session timeout in milliseconds. */
    private Integer sessionTimeoutMs;

    /** Default connection timeout in milliseconds; also the request and barrier wait deadline. */
    private Integer connectionTimeoutMs;

    /**
     * Default change-tracking flag for every connection. A connection may override it; an unset
     * value means {@code true}.
     */
    private Boolean watchChanges;

    /** Default managed subtree for every connection. */
    private String rootPath;

    /** Global default schema for node data. */
    private ZookeeperPathProperties defaultSchema;

    /** Global path schemas inherited by every connection. */
    private Map<String, ZookeeperPathProperties> schemas;

    /** Field paths excluded globally from node data comparison. */
    private Set<String> excludedFields;

    /** Default batching limits for every connection. */
    private ZookeeperBatchProperties batch = new ZookeeperBatchProperties();

    /** Whether a deleted subtree is collapsed to one entry; enabled by default. */
    private Boolean collapseDeletedSubtrees;

    /** Per-connection settings, keyed by the logical connection name. */
    private Map<String, ZookeeperConnectionProperties> connections;

    /**
     * Normalizes the global defaults and prepares every configured connection.
     */
    @PostConstruct
    public void init() {
        if (defaultSchema == null) {
            defaultSchema = new ZookeeperPathProperties();
        }
        if (schemas == null) {
            schemas = new LinkedHashMap<>();
        }
        if (excludedFields == null) {
            excludedFields = new LinkedHashSet<>();
        }
        if (connections == null) {
            connections = new LinkedHashMap<>();
        }
        connections.forEach((name, connection) -> {
            ConnectionNames.validate("ZooKeeper", name);
            if (connection == null) {
                throw new IllegalStateException("ZooKeeper connection '" + name + "' must not be empty");
            }
            connection.prepare(name, this, merger, rootResolver);
        });
    }

    /**
     * Returns configuration of a connection declared under
     * {@code integration.testing.zookeeper.connections}.
     *
     * @param name logical connection name
     * @return merged connection properties
     * @throws IllegalStateException when the connection is not configured
     */
    @SuppressWarnings("UnusedReturnValue")
    public ZookeeperConnectionProperties getConnection(String name) {
        ZookeeperConnectionProperties connection = connections == null ? null : connections.get(name);
        if (connection == null) {
            throw new IllegalStateException(String.format("ZooKeeper connection '%s' is not configured", name));
        }
        return connection;
    }
}
