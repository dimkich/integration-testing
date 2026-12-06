package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Test-only custom codec configured by a fully qualified class name.
 * <p>
 * The hex text format differs from the provider's Base64 format, so a test can prove that the
 * class path is actually used. The codec is stateless and safe for concurrent use.
 */
public final class HexSerdeCodec implements SerdeCodec<Object, TestSerdeContext> {

    private static final HexFormat HEX = HexFormat.of();

    @Override
    public Object deserialize(byte[] data, TestSerdeContext context) {
        if (data == null) {
            return null;
        }
        String hex = new String(data, StandardCharsets.US_ASCII);
        return new String(HEX.parseHex(hex), StandardCharsets.UTF_8);
    }

    @Override
    public byte[] serialize(Object object, TestSerdeContext context) {
        if (object == null) {
            return null;
        }
        String hex = HEX.formatHex(String.valueOf(object).getBytes(StandardCharsets.UTF_8));
        return hex.getBytes(StandardCharsets.US_ASCII);
    }
}
