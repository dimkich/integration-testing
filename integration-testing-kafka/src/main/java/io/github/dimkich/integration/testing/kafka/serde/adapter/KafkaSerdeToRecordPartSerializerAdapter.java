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
 * converter delegates to {@link Serde#serializer()} and carries the topic and headers of the
 * record being written.
 */
@Getter
@SuppressWarnings({"rawtypes", "unchecked"})
public class KafkaSerdeToRecordPartSerializerAdapter
        implements TestSerdeAdapter<Serde, Object, ByteBuffer, KafkaSerdeContext, ComponentRole,
        KafkaComponentProperties> {

    private final Class<Serde> sourceClass = Serde.class;

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<KafkaSerdeContext> contextClass = KafkaSerdeContext.class;

    private final Class<KafkaComponentProperties> propertiesClass = KafkaComponentProperties.class;

    @Override
    @Nullable
    public TestSerdeConverter<Object, ByteBuffer, KafkaSerdeContext> adapt(
            Serde source, KafkaComponentProperties properties, Class<Object> inputClass,
            Class<ByteBuffer> outputClass, Class<KafkaSerdeContext> contextClass, @Nullable ComponentRole role) {
        KafkaSerdeConfigurer.configure(source, properties.getProperties(), properties.getType(),
                properties.getBeanRef(), KafkaComponentRole.KEY == role);
        return TestSerdeConverter.of(inputClass, outputClass, KafkaSerdeContext.class,
                (input, context) -> TestSerdeConverter.wrap(
                        source.serializer().serialize(context.getTopic(), context.getHeaders(), input)));
    }
}
