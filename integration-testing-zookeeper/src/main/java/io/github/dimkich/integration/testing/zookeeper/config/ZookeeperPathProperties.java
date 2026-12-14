package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Settings of one znode path pattern: data serde, excluded fields and the managed/ignored flag.
 * <p>
 * Serde fields inherit the connection default schema; excluded fields are added to the
 * connection-level set. An ignored path is completely outside the framework management: it is not
 * included in the snapshot, not seeded and not removed, and a declaration below it is rejected.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ZookeeperPathProperties extends StandardSerdeProperties {

    /**
     * When {@code true}, the whole matching subtree is outside the framework management.
     * <p>
     * The field is nullable so that an unset value can inherit the global or connection default.
     * A primitive default would silently override an inherited {@code ignore: true}.
     */
    private Boolean ignore;

    /** Dot-separated fields excluded from the node data before comparison. */
    private Set<String> excludedFields = new LinkedHashSet<>();

    /**
     * Applies the {@code string} default to a terminal schema and materializes the excluded-fields
     * set. Must be called after the inheritance chain has been merged: applying the default
     * earlier would block a source of a child schema by the exclusive-group rule.
     */
    public void applyDefaultSource() {
        if (!StringUtils.hasText(getType()) && !StringUtils.hasText(getBeanRef())) {
            setType("string");
        }
        if (excludedFields == null) {
            excludedFields = new LinkedHashSet<>();
        }
    }

    /**
     * Validates the serde source configuration.
     *
     * @param path property path used in the error message
     */
    public void validate(String path) {
        SerdeRoleCollector.validate(this, path);
    }

    /**
     * Returns the effective ignore flag.
     *
     * @return {@code true} when the matching subtree is ignored
     */
    public boolean resolveIgnore() {
        return Boolean.TRUE.equals(ignore);
    }
}
