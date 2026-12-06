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
 * Test-only provider of the Base64 serializer: exercises the named-provider path of S3 content
 * serde. The format itself is configured only through {@code type: it-base64}.
 */
@Getter
public final class Base64ContentSerializerProvider
        implements TestSerdeProviderFactory<Object, ByteBuffer, TestSerdeContext, ComponentRole,
        StandardSerdeProperties> {

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    private final String name = Base64ContentFormat.NAME;

    @Override
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> create(
            StandardSerdeProperties config, Class<Object> inputClass, Class<ByteBuffer> outputClass,
            Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return new Base64ContentSerializer();
    }
}
