package io.github.dimkich.integration.testing.kafka.serde.adapter;

import io.github.dimkich.integration.testing.kafka.config.KafkaHeaderProperties;
import io.github.dimkich.integration.testing.kafka.serde.serialization.CoreKafkaHeaderSerializer;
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
 * Adapts a native Kafka {@link Serde} used for headers: every value of a
 * {@link MultiValueMap} entry is serialized by {@link Serde#serializer()}, and the result is
 * assembled into Kafka {@link Headers}.
 */
@Getter
@SuppressWarnings({"rawtypes", "unchecked"})
public class KafkaSerdeToKafkaHeaderSerializerAdapter
        implements TestSerdeAdapter<Serde, MultiValueMap, Headers, TestSerdeContext, ComponentRole,
        KafkaHeaderProperties> {

    private final Class<Serde> sourceClass = Serde.class;

    private final Class<MultiValueMap> inputClass = MultiValueMap.class;

    private final Class<Headers> outputClass = Headers.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Class<KafkaHeaderProperties> propertiesClass = KafkaHeaderProperties.class;

    @Override
    public TestSerdeConverter<MultiValueMap, Headers, TestSerdeContext> adapt(
            Serde source, KafkaHeaderProperties properties, Class<MultiValueMap> inputClass,
            Class<Headers> outputClass, Class<TestSerdeContext> contextClass,
            @Nullable ComponentRole role) {
        KafkaSerdeConfigurer.configure(source, properties.getProperties(), properties.getType(),
                properties.getBeanRef(), false);
        TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> bytes =
                TestSerdeConverter.of(Object.class, ByteBuffer.class, TestSerdeContext.class,
                        (input, context) -> TestSerdeConverter.wrap(
                                source.serializer().serialize(null, null, input)));
        return new CoreKafkaHeaderSerializer(bytes);
    }
}
