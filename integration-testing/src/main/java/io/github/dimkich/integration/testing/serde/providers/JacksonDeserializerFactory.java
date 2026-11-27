package io.github.dimkich.integration.testing.serde.providers;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.serde.*;
import io.github.dimkich.integration.testing.serde.impl.JacksonDeserializer;
import io.github.dimkich.integration.testing.serde.properties.ProviderProperties;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;

import java.lang.reflect.Type;
import java.nio.ByteBuffer;

/**
 * Base of Jackson-based deserializer providers: resolves the mapper bean (by
 * {@code objectMapperRef} or as the single bean of {@link #getMapperClass()}) and creates a
 * {@link JacksonDeserializer} targeting {@code targetClass} when configured, otherwise the
 * requested output class.
 *
 * <p>When neither {@code objectMapperRef} nor a bean is present, a default mapper is created
 * lazily on first use and cached for the lifetime of the factory.
 *
 * @see JacksonSerializerFactory
 */
@Getter
@RequiredArgsConstructor
public abstract class JacksonDeserializerFactory
        implements TestSerdeProviderFactory<ByteBuffer, Object, TestSerdeContext, ComponentRole,
        ProviderProperties> {

    @Getter(AccessLevel.NONE)
    protected final BeanResolver beanResolver;

    @Getter(AccessLevel.NONE)
    private final LazyObjectMapper defaultMapper = new LazyObjectMapper(this::createDefaultMapper);

    private final String name;

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<ProviderProperties> propertiesClass = ProviderProperties.class;

    @Override
    public TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> create(
            ProviderProperties config, Class<ByteBuffer> inputClass, Class<Object> outputClass,
            Class<TestSerdeContext> contextClass, @Nullable ComponentRole role) {
        Type targetType = config.getTargetClass() != null ? config.getTargetClass() : outputClass;
        return new JacksonDeserializer(
                beanResolver.resolve(config.getObjectMapperRef(), getMapperClass(), defaultMapper::get),
                targetType);
    }

    protected Class<? extends ObjectMapper> getMapperClass() {
        return ObjectMapper.class;
    }

    /**
     * Creates the mapper used when the context has no mapper bean. Subclasses override it for
     * non-JSON formats.
     *
     * @return default mapper
     */
    protected ObjectMapper createDefaultMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }
}
