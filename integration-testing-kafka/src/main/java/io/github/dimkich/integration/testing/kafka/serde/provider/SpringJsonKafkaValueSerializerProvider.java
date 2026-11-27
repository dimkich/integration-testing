package io.github.dimkich.integration.testing.kafka.serde.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.kafka.config.KafkaComponentProperties;
import io.github.dimkich.integration.testing.kafka.serde.KafkaComponentRole;
import io.github.dimkich.integration.testing.kafka.serde.KafkaSerdeContext;
import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.TestSerdeProviderFactory;
import io.github.dimkich.integration.testing.serde.providers.LazyObjectMapper;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.kafka.support.JacksonUtils;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Component-level {@code spring-json} serializer of a record part ({@code value} or {@code key}):
 * Spring Kafka's {@link JsonSerializer} with type-info headers. For the {@code key} role the
 * serializer switches to {@code __KeyTypeId__} (key type mapper).
 *
 * <p>The mapper is taken from {@code object-mapper-ref} or from the single {@code ObjectMapper}
 * bean. When neither is present, a default Spring Kafka mapper is created lazily and cached.
 */
@Getter
@ConditionalOnClass({ObjectMapper.class, JsonSerializer.class})
public class SpringJsonKafkaValueSerializerProvider
        implements TestSerdeProviderFactory<Object, ByteBuffer, KafkaSerdeContext, KafkaComponentRole,
        KafkaComponentProperties> {

    @Getter(AccessLevel.NONE)
    private final BeanResolver beanResolver;

    @Getter(AccessLevel.NONE)
    private final ObjectProvider<SerdeManager> serdeManager;

    @Getter(AccessLevel.NONE)
    private final LazyObjectMapper defaultMapper = new LazyObjectMapper(this::createDefaultMapper);

    private final String name;

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<KafkaSerdeContext> contextClass = KafkaSerdeContext.class;

    private final Class<KafkaComponentProperties> propertiesClass = KafkaComponentProperties.class;

    @Autowired
    public SpringJsonKafkaValueSerializerProvider(BeanResolver beanResolver,
                                                  ObjectProvider<SerdeManager> serdeManager) {
        this(beanResolver, serdeManager, "spring-json");
    }

    protected SpringJsonKafkaValueSerializerProvider(BeanResolver beanResolver,
                                                     ObjectProvider<SerdeManager> serdeManager, String name) {
        this.beanResolver = beanResolver;
        this.serdeManager = serdeManager;
        this.name = name;
    }

    @Override
    public TestSerdeConverter<Object, ByteBuffer, KafkaSerdeContext> create(
            KafkaComponentProperties config, Class<Object> inputClass, Class<ByteBuffer> outputClass,
            Class<KafkaSerdeContext> contextClass, @Nullable KafkaComponentRole role) {

        ObjectMapper mapper = beanResolver.resolve(config.getObjectMapperRef(), getMapperClass(),
                defaultMapper::get);
        JsonSerializer<Object> valueSerializer = new JsonSerializer<>(mapper);
        boolean isKey = role == KafkaComponentRole.KEY;
        Map<String, Object> serializerConfig = new HashMap<>();
        if (config.getAddTypeInfoHeaders() != null) {
            serializerConfig.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, config.getAddTypeInfoHeaders());
        }
        if (!serializerConfig.isEmpty() || isKey) {
            valueSerializer.configure(serializerConfig, isKey);
        }
        return serdeManager.getObject().adapt(valueSerializer, config, inputClass, outputClass, contextClass,
                role);
    }

    protected Class<? extends ObjectMapper> getMapperClass() {
        return ObjectMapper.class;
    }

    /**
     * Creates the mapper used when the context has no mapper bean.
     *
     * @return default mapper
     */
    protected ObjectMapper createDefaultMapper() {
        return JacksonUtils.enhancedObjectMapper();
    }
}
