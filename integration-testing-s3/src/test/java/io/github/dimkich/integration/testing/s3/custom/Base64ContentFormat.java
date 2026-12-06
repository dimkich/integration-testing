package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.experimental.UtilityClass;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Test-only Base64 text format used by the custom S3 provider pair.
 * <p>
 * The format is deliberately simple: the tests configure it through the ordinary provider name
 * and verify the resulting bytes. It is not a production format.
 */
@UtilityClass
public class Base64ContentFormat {

    /** Provider name used in {@code integration.testing.s3...keys[*].type}. */
    public static final String NAME = "it-base64";

    /**
     * Encodes a text value as Base64 of its UTF-8 bytes.
     *
     * @param value text value, may be {@code null}
     * @return read-ready buffer, or {@code null} for a {@code null} value
     */
    @Nullable
    public static ByteBuffer encode(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        byte[] bytes = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.wrap(Base64.getEncoder().encode(bytes));
    }

    /**
     * Decodes Base64 UTF-8 bytes into a text value.
     *
     * @param buffer Base64 text, may be {@code null}
     * @return decoded text, or {@code null} for a {@code null} buffer
     */
    @Nullable
    public static String decode(@Nullable ByteBuffer buffer) {
        if (buffer == null) {
            return null;
        }
        byte[] bytes = Base64.getDecoder().decode(TestSerdeConverter.toByteArray(buffer));
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
