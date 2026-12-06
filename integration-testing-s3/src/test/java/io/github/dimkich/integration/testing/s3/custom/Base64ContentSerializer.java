package io.github.dimkich.integration.testing.s3.custom;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;

import java.nio.ByteBuffer;

/**
 * Test-only serializer of the Base64 text format used by the custom S3 provider.
 */
@Getter
public final class Base64ContentSerializer
        implements TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> {

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    @Override
    public ByteBuffer convert(Object input, TestSerdeContext context) {
        return Base64ContentFormat.encode(input);
    }
}
