package io.github.dimkich.integration.testing.zookeeper.registry;

import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperPathProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/**
 * Test probe of the eager path-schema resolution.
 * <p>
 * The probe builds the registry directly, so an XML case can cover the startup failure that a
 * valid application context never triggers.
 */
public class ZookeeperSchemaProbe {

    private final SerdeManager serdeManager;
    private final FieldExclusionProcessor fieldExclusionProcessor;
    private final ZookeeperReservedPaths reservedPaths;

    /**
     * Creates a probe.
     *
     * @param serdeManager            serde subsystem
     * @param fieldExclusionProcessor excluded-fields compiler
     * @param reservedPaths           reserved subtrees of the framework namespace
     */
    public ZookeeperSchemaProbe(SerdeManager serdeManager,
                                FieldExclusionProcessor fieldExclusionProcessor,
                                ZookeeperReservedPaths reservedPaths) {
        this.serdeManager = serdeManager;
        this.fieldExclusionProcessor = fieldExclusionProcessor;
        this.reservedPaths = reservedPaths;
    }

    /**
     * Checks that an invalid schema fails when the registry is initialized.
     *
     * @return simple name of the failure, or {@code ok} when the schema was accepted
     */
    public String invalidSchemaFailsOnInit() {
        ZookeeperConnectionProperties connection = new ZookeeperConnectionProperties();
        ZookeeperPathProperties schema = new ZookeeperPathProperties();
        schema.setType("missing-type");
        connection.setDefaultSchema(schema);
        connection.setSchemas(new LinkedHashMap<>());
        connection.setExcludedFields(new LinkedHashSet<>());
        try {
            new ZookeeperPathSchemaRegistry(connection, serdeManager, fieldExclusionProcessor,
                    reservedPaths).init();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that an ignored connection default hides an unmatched path while an explicit path
     * schema re-enables its own subtree.
     *
     * @return management flags of an unmatched path and of the explicit subtree
     */
    public String defaultIgnore() {
        ZookeeperConnectionProperties connection = new ZookeeperConnectionProperties();
        ZookeeperPathProperties defaults = new ZookeeperPathProperties();
        defaults.setType("string");
        defaults.setIgnore(true);
        connection.setDefaultSchema(defaults);

        ZookeeperPathProperties open = new ZookeeperPathProperties();
        open.setType("string");
        open.setIgnore(false);
        connection.getSchemas().put("/test/open", open);
        connection.setExcludedFields(new LinkedHashSet<>());

        ZookeeperPathSchemaRegistry registry = new ZookeeperPathSchemaRegistry(connection,
                serdeManager, fieldExclusionProcessor, reservedPaths);
        registry.init();
        return "unmatched=" + registry.isManaged(new ZookeeperPath("/test/other"))
                + ",explicit=" + registry.isManaged(new ZookeeperPath("/test/open"))
                + ",child=" + registry.isManaged(new ZookeeperPath("/test/open/child"));
    }
}
