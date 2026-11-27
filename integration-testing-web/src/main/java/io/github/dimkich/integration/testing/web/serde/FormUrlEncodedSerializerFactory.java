package io.github.dimkich.integration.testing.web.serde;

import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.TestSerdeProviderFactory;
import io.github.dimkich.integration.testing.serde.properties.ProviderProperties;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;

/**
 * Provider {@code form-urlencoded}: writes an {@code application/x-www-form-urlencoded} body from
 * a map or an object.
 */
@Getter
@RequiredArgsConstructor
public class FormUrlEncodedSerializerFactory implements TestSerdeProviderFactory<Object, ByteBuffer,
        TestSerdeContext, ComponentRole, ProviderProperties> {

    @Getter(AccessLevel.NONE)
    private final BeanResolver beanResolver;

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<ProviderProperties> propertiesClass = ProviderProperties.class;

    private final String name = "form-urlencoded";

    @Override
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> create(
            ProviderProperties config, Class<Object> inputClass, Class<ByteBuffer> outputClass,
            Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return new FormUrlEncodedSerializer(config.getObjectMapperRef(), beanResolver);
    }
}
