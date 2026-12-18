package io.github.dimkich.integration.testing.kafka.serde.text;

import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serializer;

import java.util.Map;

/**
 * Test {@link Serde} that delegates both configuration and conversion to the configured
 * string serializer and deserializer.
 */
public class ConfiguredStringSerde implements Serde<String> {

    private final ConfiguredStringSerializer serializer = new ConfiguredStringSerializer();
    private final ConfiguredStringDeserializer deserializer = new ConfiguredStringDeserializer();

    @Override
    public void configure(Map<String, ?> configs, boolean isKey) {
        serializer.configure(configs, isKey);
        deserializer.configure(configs, isKey);
    }

    @Override
    public Serializer<String> serializer() {
        return serializer;
    }

    @Override
    public Deserializer<String> deserializer() {
        return deserializer;
    }
}
