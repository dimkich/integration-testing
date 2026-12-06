package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;

/**
 * Text codec of an object body whose content type declares a non-UTF-8 charset.
 * <p>
 * The charset is part of the S3 object metadata, not of the serde configuration, so the codec
 * bypasses the configured provider and encodes or decodes the text directly. Raw bytes are passed
 * through unchanged because they are already encoded. The serde context is ignored: the format
 * depends only on the declared charset. The resolver adapts this codec through the serde pipeline,
 * so configured decorators, including a binary envelope, still apply.
 */
@RequiredArgsConstructor
final class S3CharsetCodec implements SerdeCodec<Object, TestSerdeContext> {

    private final Charset charset;

    @Override
    public Object deserialize(byte[] data, TestSerdeContext context) {
        return data == null ? null : new String(data, charset);
    }

    @Override
    public byte[] serialize(Object object, TestSerdeContext context) {
        if (object == null) {
            return null;
        }
        if (object instanceof byte[] bytes) {
            return bytes;
        }
        if (object instanceof ByteBuffer buffer) {
            return TestSerdeConverter.toByteArray(buffer);
        }
        return object.toString().getBytes(charset);
    }
}
