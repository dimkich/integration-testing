package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;

import java.nio.ByteBuffer;

/**
 * Test-only deserializer of the Base64 text format used by the custom S3 provider.
 */
@Getter
public final class Base64ContentDeserializer
        implements TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> {

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    @Override
    public Object convert(ByteBuffer input, TestSerdeContext context) {
        return Base64ContentFormat.decode(input);
    }
}
