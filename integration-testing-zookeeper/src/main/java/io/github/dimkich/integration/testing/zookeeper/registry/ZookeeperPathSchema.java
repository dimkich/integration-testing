package io.github.dimkich.integration.testing.zookeeper.registry;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Resolved schema of one znode path: the data codec, the fields excluded from the comparison and
 * the ignored flag.
 * <p>
 * The schema is built once from the connection configuration, when the registry is initialized.
 * The codec and the exclusion tree are created eagerly, so an invalid serde configuration fails at
 * startup instead of the first read of the corresponding path.
 */
@Getter
@RequiredArgsConstructor
final class ZookeeperPathSchema {

    private final boolean ignore;
    private final SerdeCodec<Object, TestSerdeContext> codec;
    private final FieldExclusionTree excludedFields;

    /**
     * Reads znode data: deserializes it and removes the excluded fields.
     *
     * @param data raw node data, may be {@code null}
     * @return deserialized content, or {@code null} when the node has no data
     */
    Object read(byte[] data) {
        if (data == null) {
            return null;
        }
        Object value = codec.deserialize(data);
        excludedFields.process(value);
        return value;
    }

    /**
     * Serializes a declared value into raw node data.
     *
     * @param value value to serialize, may be {@code null}
     * @return serialized bytes, or {@code null} for a node without data
     */
    byte[] write(Object value) {
        return codec.serialize(value);
    }
}
