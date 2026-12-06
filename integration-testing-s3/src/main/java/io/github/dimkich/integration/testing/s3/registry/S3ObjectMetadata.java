package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.RequiredArgsConstructor;

/**
 * Everything needed to read and write one object: the codec of its body and the fields excluded
 * from the comparison.
 * <p>
 * The metadata is resolved once per codec key and cached by {@link S3CodecResolver}; the object
 * body itself is not kept here. The codec is used both to deserialize an uploaded object and to
 * serialize a seed value before it is uploaded.
 */
@RequiredArgsConstructor
class S3ObjectMetadata {

    private final SerdeCodec<Object, TestSerdeContext> codec;
    private final FieldExclusionTree excludedFields;

    /**
     * Reads an object body: deserializes it and removes the excluded fields.
     *
     * @param data raw object bytes, may be {@code null}
     * @return deserialized content
     */
    Object read(byte[] data) {
        Object value = codec.deserialize(data);
        excludedFields.process(value);
        return value;
    }

    /**
     * Serializes a Java object into raw bytes for upload to S3.
     *
     * @param value the value to serialize, may be {@code null}
     * @return serialized bytes
     */
    byte[] write(Object value) {
        return codec.serialize(value);
    }
}
