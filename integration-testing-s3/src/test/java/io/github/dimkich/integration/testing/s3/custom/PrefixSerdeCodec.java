package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;

import java.nio.charset.StandardCharsets;

/**
 * Test-only custom codec configured by a bean reference.
 * <p>
 * The prefix format differs from both the provider's Base64 and the class path's hex format, so a
 * test can prove that the {@code bean-ref} path is actually used. The codec is stateless and safe
 * for concurrent use.
 */
public final class PrefixSerdeCodec implements SerdeCodec<Object, TestSerdeContext> {

    private static final String PREFIX = "bean:";

    @Override
    public Object deserialize(byte[] data, TestSerdeContext context) {
        if (data == null) {
            return null;
        }
        String text = new String(data, StandardCharsets.UTF_8);
        if (!text.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Prefix codec expects '" + PREFIX + "' but got '" + text + "'");
        }
        return text.substring(PREFIX.length());
    }

    @Override
    public byte[] serialize(Object object, TestSerdeContext context) {
        if (object == null) {
            return null;
        }
        return (PREFIX + object).getBytes(StandardCharsets.UTF_8);
    }
}
