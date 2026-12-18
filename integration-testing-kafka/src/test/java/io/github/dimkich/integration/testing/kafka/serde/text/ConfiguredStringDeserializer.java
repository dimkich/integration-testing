package io.github.dimkich.integration.testing.kafka.serde.text;

import org.apache.kafka.common.serialization.Deserializer;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Test deserializer that verifies {@code configure(Map, boolean)} received the expected
 * properties and key flag before deserializing a UTF-8 string.
 */
public class ConfiguredStringDeserializer implements Deserializer<String> {

    private boolean configured;

    @Override
    public void configure(Map<String, ?> configs, boolean isKey) {
        if (!"configured".equals(String.valueOf(configs.get("test.marker")))) {
            throw new IllegalStateException("Missing test.marker in deserializer properties: " + configs);
        }
        boolean expectedKey = Boolean.parseBoolean(String.valueOf(configs.get("test.isKey")));
        if (expectedKey != isKey) {
            throw new IllegalStateException("Unexpected deserializer isKey: expected " + expectedKey + ", got " + isKey);
        }
        configured = true;
    }

    @Override
    public String deserialize(String topic, byte[] data) {
        if (!configured) {
            throw new IllegalStateException("Deserializer was not configured");
        }
        return data == null ? null : new String(data, StandardCharsets.UTF_8);
    }
}
