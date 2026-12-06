package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.TestSerdeProviderFactory;
import lombok.Getter;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;

/**
 * Test-only provider of the Base64 deserializer: exercises the named-provider path of S3 content
 * serde. The format itself is configured only through {@code type: it-base64}.
 */
@Getter
public final class Base64ContentDeserializerProvider
        implements TestSerdeProviderFactory<ByteBuffer, Object, TestSerdeContext, ComponentRole,
        StandardSerdeProperties> {

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    private final String name = Base64ContentFormat.NAME;

    @Override
    public TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> create(
            StandardSerdeProperties config, Class<ByteBuffer> inputClass, Class<Object> outputClass,
            Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return new Base64ContentDeserializer();
    }
}
