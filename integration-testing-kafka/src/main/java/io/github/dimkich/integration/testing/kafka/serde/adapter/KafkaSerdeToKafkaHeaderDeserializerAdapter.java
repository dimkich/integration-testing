package io.github.dimkich.integration.testing.kafka.serde.adapter;

import io.github.dimkich.integration.testing.kafka.config.KafkaHeaderProperties;
import io.github.dimkich.integration.testing.kafka.serde.deserialization.CoreKafkaHeaderDeserializer;
import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.TestSerdeAdapter;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Serde;
import org.springframework.lang.Nullable;
import org.springframework.util.MultiValueMap;

import java.nio.ByteBuffer;

/**
 * Adapts a native Kafka {@link Serde} used for headers: every Kafka header is deserialized by
 * {@link Serde#deserializer()} and collected into a {@link MultiValueMap}.
 */
@Getter
@SuppressWarnings("rawtypes")
public class KafkaSerdeToKafkaHeaderDeserializerAdapter
        implements TestSerdeAdapter<Serde, Headers, MultiValueMap, TestSerdeContext, ComponentRole,
        KafkaHeaderProperties> {

    private final Class<Serde> sourceClass = Serde.class;

    private final Class<Headers> inputClass = Headers.class;

    private final Class<MultiValueMap> outputClass = MultiValueMap.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<KafkaHeaderProperties> propertiesClass = KafkaHeaderProperties.class;

    @Override
    public TestSerdeConverter<Headers, MultiValueMap, TestSerdeContext> adapt(
            Serde source, KafkaHeaderProperties properties, Class<Headers> inputClass,
            Class<MultiValueMap> outputClass, Class<TestSerdeContext> contextClass,
            @Nullable ComponentRole role) {
        KafkaSerdeConfigurer.configure(source, properties.getProperties(), properties.getType(),
                properties.getBeanRef(), false);
        TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> bytes =
                TestSerdeConverter.of(ByteBuffer.class, Object.class, TestSerdeContext.class,
                        (input, context) -> source.deserializer().deserialize(null, null,
                                TestSerdeConverter.toByteArray(input)));
        return new CoreKafkaHeaderDeserializer(bytes);
    }
}
