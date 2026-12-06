package io.github.dimkich.integration.testing.serde.codec;

import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeAdapter;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;

/**
 * Adapts a {@link SerdeCodec} source to a core serializer converter.
 * <p>
 * The adapter lets a custom codec be configured in the ordinary serde fields: {@code type} with a
 * class name or {@code bean-ref} with a bean name. The codec owns both directions, while the
 * adapter exposes only the serializing one; {@link SerdeCodecDeserializerAdapter} exposes the
 * other. Because the result is a standard converter, binary envelopes and other decorators are
 * applied by the core serde pipeline. The codec is always called with the context of the request,
 * so a codec with a custom context receives it as well.
 *
 * @see SerdeCodecDeserializerAdapter
 */
@Getter
@SuppressWarnings({"rawtypes", "unchecked"})
public class SerdeCodecSerializerAdapter implements TestSerdeAdapter<SerdeCodec, Object, ByteBuffer,
        TestSerdeContext, ComponentRole, StandardSerdeProperties> {

    private final Class<SerdeCodec> sourceClass = SerdeCodec.class;

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    @Override
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> adapt(
            SerdeCodec source, StandardSerdeProperties properties, Class<Object> inputClass,
            Class<ByteBuffer> outputClass, Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return TestSerdeConverter.of(inputClass, outputClass, contextClass,
                (input, context) -> TestSerdeConverter.wrap(source.serialize(input, context)));
    }
}
