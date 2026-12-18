package io.github.dimkich.integration.testing.kafka.serde.adapter;

import io.github.dimkich.integration.testing.kafka.config.KafkaComponentProperties;
import io.github.dimkich.integration.testing.kafka.serde.KafkaComponentRole;
import io.github.dimkich.integration.testing.kafka.serde.KafkaSerdeContext;
import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.TestSerdeAdapter;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;
import org.apache.kafka.common.serialization.Serde;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;

/**
 * Adapts a native Kafka {@link Serde} used as a record part (key or value): the produced
 * converter delegates to {@link Serde#deserializer()} and carries the topic and headers of the
 * record being read.
 */
@Getter
@SuppressWarnings("rawtypes")
public class KafkaSerdeToRecordPartDeserializerAdapter
        implements TestSerdeAdapter<Serde, ByteBuffer, Object, KafkaSerdeContext, ComponentRole,
        KafkaComponentProperties> {

    private final Class<Serde> sourceClass = Serde.class;

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<KafkaSerdeContext> contextClass = KafkaSerdeContext.class;

    private final Class<KafkaComponentProperties> propertiesClass = KafkaComponentProperties.class;

    @Override
    @Nullable
    public TestSerdeConverter<ByteBuffer, Object, KafkaSerdeContext> adapt(
            Serde source, KafkaComponentProperties properties, Class<ByteBuffer> inputClass,
            Class<Object> outputClass, Class<KafkaSerdeContext> contextClass, @Nullable ComponentRole role) {
        KafkaSerdeConfigurer.configure(source, properties.getProperties(), properties.getType(),
                properties.getBeanRef(), KafkaComponentRole.KEY == role);
        return TestSerdeConverter.of(inputClass, outputClass, KafkaSerdeContext.class,
                (input, context) -> source.deserializer().deserialize(context.getTopic(),
                        context.getHeaders(), TestSerdeConverter.toByteArray(input)));
    }
}
