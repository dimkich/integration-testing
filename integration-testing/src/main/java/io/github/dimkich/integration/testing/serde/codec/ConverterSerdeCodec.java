package io.github.dimkich.integration.testing.serde.codec;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;

/**
 * Default {@link SerdeCodec}: a pair of core serde converters.
 * <p>
 * The context-aware methods delegate to the converters; the context-free methods are inherited
 * from {@link SerdeCodec} and use {@link TestSerdeContext#EMPTY}. Both directions come from the
 * same serde configuration, so the serializer and the deserializer of a component always share
 * the same format. The core converters work with {@link ByteBuffer}; this codec is the boundary of
 * a platform API that operates on {@code byte[]}.
 *
 * @param <V> Java value type
 * @param <C> serialization context type
 */
@RequiredArgsConstructor
public class ConverterSerdeCodec<V, C extends TestSerdeContext> implements SerdeCodec<V, C> {

    /** Serializes a Java object into a serde binary buffer. */
    private final TestSerdeConverter<V, ByteBuffer, C> serializer;

    /** Deserializes a serde binary buffer into a Java object. */
    private final TestSerdeConverter<ByteBuffer, V, C> deserializer;

    @Override
    public V deserialize(byte[] data, C context) {
        return deserializer.convert(data == null ? null : ByteBuffer.wrap(data), context);
    }

    @Override
    public byte[] serialize(V object, C context) {
        return TestSerdeConverter.toByteArray(serializer.convert(object, context));
    }
}
