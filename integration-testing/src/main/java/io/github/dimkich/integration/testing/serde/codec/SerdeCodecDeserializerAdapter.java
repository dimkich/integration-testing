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
 * Adapts a {@link SerdeCodec} source to a core deserializer converter.
 * <p>
 * The adapter lets a custom codec be configured in the ordinary serde fields: {@code type} with a
 * class name or {@code bean-ref} with a bean name. The codec owns both directions, while the
 * adapter exposes only the deserializing one; {@link SerdeCodecSerializerAdapter} exposes the
 * other. Because the result is a standard converter, binary envelopes and other decorators are
 * applied by the core serde pipeline. The codec is always called with the context of the request,
 * so a codec with a custom context receives it as well.
 *
 * @see SerdeCodecSerializerAdapter
 */
@Getter
@SuppressWarnings({"rawtypes", "unchecked"})
public class SerdeCodecDeserializerAdapter implements TestSerdeAdapter<SerdeCodec, ByteBuffer, Object,
        TestSerdeContext, ComponentRole, StandardSerdeProperties> {

    private final Class<SerdeCodec> sourceClass = SerdeCodec.class;

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    @Override
    public TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> adapt(
            SerdeCodec source, StandardSerdeProperties properties, Class<ByteBuffer> inputClass,
            Class<Object> outputClass, Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return TestSerdeConverter.of(inputClass, outputClass, contextClass,
                (input, context) -> source.deserialize(TestSerdeConverter.toByteArray(input), context));
    }
}
