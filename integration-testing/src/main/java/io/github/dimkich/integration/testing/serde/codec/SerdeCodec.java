package io.github.dimkich.integration.testing.serde.codec;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;

/**
 * Bidirectional codec of a raw byte representation and a Java value.
 * <p>
 * A codec is the natural extension point for a platform whose data component is a raw byte value:
 * it handles both directions with one source, unlike a pair of one-way serde converters.
 * A custom implementation can be configured by a fully qualified class name in {@code type} or by
 * {@code bean-ref}; {@link SerdeCodecSerializerAdapter} and {@link SerdeCodecDeserializerAdapter}
 * bridge it to the core serde converters, so decorators such as a binary envelope keep working.
 * <p>
 * The context-aware methods are the primary contract. The context-free methods are a convenience
 * for codecs that do not depend on the platform context: they use {@link TestSerdeContext#EMPTY}
 * and are intended for a codec whose context type is {@link TestSerdeContext}. A codec with a
 * custom context overrides them or uses the context-aware methods.
 * <p>
 * An implementation must handle {@code null}, must not mutate the input array and must be safe for
 * concurrent use. A codec configured by class is instantiated once per direction, so a stateful
 * codec has to be configured as a bean.
 *
 * @param <V> Java value type
 * @param <C> serialization context type
 */
public interface SerdeCodec<V, C extends TestSerdeContext> {

    /**
     * Deserializes raw bytes into a Java value.
     *
     * @param data    raw bytes, may be {@code null}
     * @param context transport context of the conversion
     * @return the deserialized value
     */
    V deserialize(byte[] data, C context);

    /**
     * Serializes a Java value into raw bytes.
     *
     * @param object  the value to serialize, may be {@code null}
     * @param context transport context of the conversion
     * @return serialized bytes
     */
    byte[] serialize(V object, C context);

    /**
     * Deserializes raw bytes using {@link TestSerdeContext#EMPTY}. Intended for a codec whose
     * context type is {@link TestSerdeContext}; a codec with a custom context overrides this method
     * or uses {@code deserialize(data, context)}.
     *
     * @param data raw bytes, may be {@code null}
     * @return the deserialized value
     */
    @SuppressWarnings("unchecked")
    default V deserialize(byte[] data) {
        return deserialize(data, (C) TestSerdeContext.EMPTY);
    }

    /**
     * Serializes a Java value using {@link TestSerdeContext#EMPTY}. Intended for a codec whose
     * context type is {@link TestSerdeContext}; a codec with a custom context overrides this method
     * or uses {@code serialize(object, context)}.
     *
     * @param object the value to serialize, may be {@code null}
     * @return serialized bytes
     */
    @SuppressWarnings("unchecked")
    default byte[] serialize(V object) {
        return serialize(object, (C) TestSerdeContext.EMPTY);
    }
}
