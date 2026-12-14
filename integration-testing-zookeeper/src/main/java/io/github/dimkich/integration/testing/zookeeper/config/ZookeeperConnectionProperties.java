package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Settings of one logical ZooKeeper connection.
 * <p>
 * The connection name is also the storage name used in {@code <init name="...">} and
 * {@code <diff storage="...">}. The connection is containerized by default; a {@code container}
 * block overrides the defaults or disables the container, and takes precedence over
 * {@code connect-string} and {@code host}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ZookeeperConnectionProperties extends ZookeeperConnectionBaseProperties {

    /**
     * Managed subtree. Everything outside it is neither read, nor seeded, nor removed. A blank
     * value means the server root; the value is normalized during preparation.
     */
    private String rootPath;

    /**
     * Default serde of node data. A path schema inherits the fields it does not set from this
     * configuration.
     */
    private ZookeeperPathProperties defaultSchema;

    /**
     * Settings by absolute normalized path prefix. The longest matching prefix wins; an unmatched
     * path uses {@link #defaultSchema}.
     */
    private Map<String, ZookeeperPathProperties> schemas = new LinkedHashMap<>();

    /** Dot-separated fields excluded from node data before comparison. */
    private Set<String> excludedFields = new LinkedHashSet<>();

    /**
     * Whether a deleted subtree is written as one {@code delete} of its topmost node. Enabled by
     * default; disable it to assert every removed znode separately.
     */
    private Boolean collapseDeletedSubtrees;

    /**
     * Normalizes the connection, merges the global defaults and validates the result.
     *
     * @param name     connection name used in error messages
     * @param defaults global module settings
     * @param merger   property inheritance merger
     * @param rootResolver root normalizer and validator
     */
    public void prepare(String name, ZookeeperProperties defaults, PropertyInheritanceMerger merger,
                        ZookeeperRootResolver rootResolver) {
        if (schemas == null) {
            schemas = new LinkedHashMap<>();
        }
        if (defaultSchema == null) {
            defaultSchema = new ZookeeperPathProperties();
        }
        if (excludedFields == null) {
            excludedFields = new LinkedHashSet<>();
        }
        merger.merge(this, defaults);
        defaultSchema.applyDefaultSource();
        defaultSchema.validate("connections[" + name + "].defaultSchema");
        schemas.replaceAll((pattern, properties) -> {
            if (!StringUtils.hasText(pattern)) {
                throw new IllegalStateException("ZooKeeper path pattern must not be blank");
            }
            try {
                new ZookeeperPath(pattern);
            } catch (IllegalStateException e) {
                throw new IllegalStateException("ZooKeeper path pattern '" + pattern
                        + "' must be an absolute normalized path", e);
            }
            ZookeeperPathProperties target = properties == null ? new ZookeeperPathProperties() : properties;
            if (target.getExcludedFields() == null) {
                target.setExcludedFields(new LinkedHashSet<>());
            }
            merger.merge(target, defaultSchema);
            merger.merge(target, this);
            target.applyDefaultSource();
            SerdeRoleCollector.validate(target, "connections[" + name + "].schemas[" + pattern + "]");
            return target;
        });
        setRootPath(rootResolver.resolve(getRootPath()).path().value());
        if (!isContainerized()) {
            validateExternal(name);
        }
    }

    /**
     * Returns whether a deleted subtree is collapsed to one entry.
     *
     * @return {@code true} when the setting is absent or enabled
     */
    public boolean isCollapseDeletedSubtrees() {
        return collapseDeletedSubtrees == null || collapseDeletedSubtrees;
    }

    /**
     * Returns the managed subtree boundary.
     *
     * @return root path value object
     */
    public ZookeeperRoot resolveRoot() {
        return new ZookeeperRoot(new ZookeeperPath(rootPath));
    }
}
