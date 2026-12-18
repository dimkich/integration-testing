package io.github.dimkich.integration.testing.kafka.serde.text;

import org.apache.kafka.common.serialization.Serializer;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Test serializer that verifies {@code configure(Map, boolean)} received the expected
 * properties and key flag before serializing a UTF-8 string.
 */
public class ConfiguredStringSerializer implements Serializer<String> {

    private boolean configured;

    @Override
    public void configure(Map<String, ?> configs, boolean isKey) {
        if (!"configured".equals(String.valueOf(configs.get("test.marker")))) {
            throw new IllegalStateException("Missing test.marker in serializer properties: " + configs);
        }
        boolean expectedKey = Boolean.parseBoolean(String.valueOf(configs.get("test.isKey")));
        if (expectedKey != isKey) {
            throw new IllegalStateException("Unexpected serializer isKey: expected " + expectedKey + ", got " + isKey);
        }
        configured = true;
    }

    @Override
    public byte[] serialize(String topic, String data) {
        if (!configured) {
            throw new IllegalStateException("Serializer was not configured");
        }
        return data == null ? null : data.getBytes(StandardCharsets.UTF_8);
    }
}
