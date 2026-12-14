package io.github.dimkich.integration.testing.zookeeper.registry;

import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import io.github.dimkich.integration.testing.util.PrefixTrie;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperPathProperties;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathPolicy;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Set;

/**
 * Resolves the schema of a znode path by the longest matching prefix and converts node data.
 * <p>
 * When no prefix matches, the connection default schema is used. An ignored prefix hides the
 * whole matching subtree: the reader does not descend into it and the seeder does not manage it.
 * The reserved subtrees are part of the same policy, so a caller asks one predicate
 * {@link #isManaged(ZookeeperPath)} instead of combining a schema flag with a global static check.
 * <p>
 * The registry is also the {@link ZookeeperNodeSerde} implementation of the connection, so the
 * model and the storage depend only on the narrow port and not on the schema registry itself.
 * Every configured schema is resolved during initialization: an invalid serde configuration fails
 * at startup, before any test runs.
 */
@RequiredArgsConstructor
public class ZookeeperPathSchemaRegistry implements ZookeeperNodeSerde, ZookeeperPathPolicy {

    private final ZookeeperConnectionProperties connection;
    private final SerdeManager serdeManager;
    private final FieldExclusionProcessor fieldExclusionProcessor;
    private final ZookeeperReservedPaths reservedPaths;
    private final PrefixTrie<ZookeeperPathSchema> patterns = new PrefixTrie<>();

    private ZookeeperPathSchema defaultSchema;

    /**
     * Builds the prefix trie, resolves every configured schema and the connection defaults.
     * <p>
     * Resolution is eager on purpose: a missing converter, an unknown type or a missing bean is a
     * configuration error and must fail the context startup, not a read in the middle of a test.
     */
    @PostConstruct
    void init() {
        this.defaultSchema = createSchema(connection.getDefaultSchema().resolveIgnore(),
                connection.getDefaultSchema(), connection.getExcludedFields());
        for (Map.Entry<String, ZookeeperPathProperties> entry : connection.getSchemas().entrySet()) {
            ZookeeperPathProperties properties = entry.getValue();
            patterns.insert(entry.getKey(), createSchema(properties.resolveIgnore(), properties,
                    properties.getExcludedFields()));
        }
    }

    private ZookeeperPathSchema createSchema(boolean ignore, StandardSerdeProperties content,
                                             Set<String> excludedFields) {
        return new ZookeeperPathSchema(ignore,
                serdeManager.resolveCodec(content, Object.class, null),
                fieldExclusionProcessor.compile(excludedFields));
    }

    /**
     * Resolves the schema of a znode path.
     *
     * @param path absolute znode path
     * @return matched schema, or the connection defaults
     */
    ZookeeperPathSchema resolve(ZookeeperPath path) {
        ZookeeperPathSchema matched = patterns.findLongest(path.value());
        return matched == null ? defaultSchema : matched;
    }

    @Override
    public boolean isManaged(ZookeeperPath path) {
        return !reservedPaths.contains(path) && !resolve(path).isIgnore();
    }

    @Override
    public ZookeeperNode read(ZookeeperPath path, ZookeeperRawNode raw) {
        return new ZookeeperNode(resolve(path).read(raw.data()), raw.ephemeral());
    }

    @Override
    public byte[] write(ZookeeperPath path, ZookeeperNode node) {
        return resolve(path).write(node.getData());
    }
}
