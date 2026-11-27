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
 * Provider {@code form-urlencoded}: reads an {@code application/x-www-form-urlencoded} body into
 * a map or a target object.
 */
@Getter
@RequiredArgsConstructor
public class FormUrlEncodedDeserializerFactory implements TestSerdeProviderFactory<ByteBuffer, Object,
        TestSerdeContext, ComponentRole, ProviderProperties> {

    @Getter(AccessLevel.NONE)
    private final BeanResolver beanResolver;

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<ProviderProperties> propertiesClass = ProviderProperties.class;

    private final String name = "form-urlencoded";

    @Override
    public TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> create(
            ProviderProperties config, Class<ByteBuffer> inputClass, Class<Object> outputClass,
            Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        return new FormUrlEncodedDeserializer(config.getTargetClass(), config.getObjectMapperRef(), beanResolver);
    }
}
