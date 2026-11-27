package io.github.dimkich.integration.testing.web.serde;

import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.RequiredArgsConstructor;

import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Converts payloads with an explicitly configured serde declaration. Resolved converters are
 * cached per configuration and target type, because resolving through {@link SerdeManager} on
 * every message revalidates the configuration and looks up provider beans.
 * <p>
 * The cache relies on two properties of the configuration: it is not mutated after binding, and
 * the resolved converters are stateless and safe for concurrent use.
 */
@RequiredArgsConstructor
public class WebSerdeResolver {
    private static final byte[] EMPTY = new byte[0];

    private final SerdeManager serdeManager;
    private final Map<SerdeKey, TestSerdeConverter<Object, ByteBuffer, TestSerdeContext>> serializers =
            new ConcurrentHashMap<>();
    private final Map<SerdeKey, TestSerdeConverter<ByteBuffer, Object, TestSerdeContext>> deserializers =
            new ConcurrentHashMap<>();

    /**
     * Serializes a payload using the given converter configuration.
     *
     * @param source converter configuration
     * @param body   payload
     * @return encoded payload
     */
    public ByteBuffer serialize(StandardSerdeProperties source, Object body) {
        if (source == null) {
            throw new IllegalStateException("Serde configuration is not defined for the payload");
        }
        SerdeKey key = SerdeKey.of(source, source.getTargetClass());
        TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> converter = serializers.get(key);
        if (converter == null) {
            converter = TestSerdeConverter.uncheckedCast(
                    serdeManager.resolve(source, Object.class, ByteBuffer.class, TestSerdeContext.class, null));
            converter = putIfAbsent(serializers, key, converter);
        }
        return converter.convert(body, TestSerdeContext.EMPTY);
    }

    /**
     * Serializes a payload into the bytes that are written to the transport.
     *
     * @param source converter configuration
     * @param body   payload
     * @return encoded bytes
     */
    public byte[] toBytes(StandardSerdeProperties source, Object body) {
        return copy(serialize(source, body));
    }

    /**
     * Serializes a payload into a read-ready buffer whose content is owned by the transport.
     * <p>
     * The converter contract forbids reusing the returned buffer, so an HTTP response can wrap it
     * without copying. The caller must not change the position or limit of the buffer.
     *
     * @param source converter configuration
     * @param body   payload
     * @return encoded buffer, or {@code null} for an empty payload
     */
    public ByteBuffer toBuffer(StandardSerdeProperties source, Object body) {
        return serialize(source, body);
    }

    /**
     * Serializes a payload into text, for example an SSE {@code data} field.
     *
     * @param source converter configuration
     * @param body   payload
     * @return encoded text
     */
    public String toText(StandardSerdeProperties source, Object body) {
        return new String(toBytes(source, body), StandardCharsets.UTF_8);
    }

    /**
     * Deserializes a payload using the given converter configuration.
     *
     * @param source converter configuration
     * @param body   raw payload
     * @param target target type
     * @return decoded payload
     */
    public Object deserialize(StandardSerdeProperties source, ByteBuffer body, Type target) {
        if (source == null) {
            throw new IllegalStateException("Serde configuration is not defined for the payload");
        }
        SerdeKey key = SerdeKey.of(source, target);
        TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> converter = deserializers.get(key);
        if (converter == null) {
            StandardSerdeProperties properties = source.getTargetClass() == target
                    ? source : source.toBuilder().targetClass(target).build();
            converter = TestSerdeConverter.uncheckedCast(
                    serdeManager.resolve(properties, ByteBuffer.class, Object.class, TestSerdeContext.class, null));
            converter = putIfAbsent(deserializers, key, converter);
        }
        return converter.convert(body, TestSerdeContext.EMPTY);
    }

    private byte[] copy(ByteBuffer encoded) {
        byte[] bytes = TestSerdeConverter.toByteArray(encoded);
        return bytes == null ? EMPTY : bytes;
    }

    private static <K, V> V putIfAbsent(Map<K, V> cache, K key, V value) {
        V existing = cache.putIfAbsent(key, value);
        return existing == null ? value : existing;
    }

    private record SerdeKey(String beanRef, String type, Type targetClass, String objectMapperRef,
                            String binaryEnvelope) {

        static SerdeKey of(StandardSerdeProperties properties, Type targetClass) {
            return new SerdeKey(properties.getBeanRef(), properties.getType(), targetClass,
                    properties.getObjectMapperRef(), properties.getBinaryEnvelope());
        }
    }
}
