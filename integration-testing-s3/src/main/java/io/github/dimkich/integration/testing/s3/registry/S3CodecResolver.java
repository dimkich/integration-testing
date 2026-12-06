package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.ConverterSerdeCodec;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves and caches the codec of an object body.
 * <p>
 * A codec depends only on the matched key configuration, the effective serde source and the
 * charset. The cache is therefore keyed by the configuration and the resolved source, not by the
 * object identity, so a suite with many keys under one pattern keeps one codec per format instead
 * of one per object.
 * <p>
 * A charset-specific text codec is still adapted through {@link SerdeManager}, so decorators such
 * as a binary envelope keep working for non-UTF-8 bodies.
 */
@RequiredArgsConstructor
public class S3CodecResolver {

    private final SerdeManager serdeManager;
    private final FieldExclusionProcessor fieldExclusionProcessor;
    private final Map<S3CodecKey, S3ObjectMetadata> metadataCache = new ConcurrentHashMap<>();

    /**
     * Returns the cached metadata of an object, creating it when this configuration and format
     * are seen for the first time.
     *
     * @param config      matched key configuration
     * @param key         object key used to infer the format
     * @param contentType content type returned by S3, may be {@code null}
     * @return codec and excluded-fields metadata
     */
    S3ObjectMetadata metadata(S3KeyConfig config, String key, String contentType) {
        S3CodecKey codecKey = S3CodecKey.of(config, key, contentType);
        return metadataCache.computeIfAbsent(codecKey, ignored -> createMetadata(config, codecKey));
    }

    private S3ObjectMetadata createMetadata(S3KeyConfig config, S3CodecKey codecKey) {
        return new S3ObjectMetadata(
                resolveCodec(config.content(), codecKey),
                fieldExclusionProcessor.compile(config.excludedFields()));
    }

    private SerdeCodec<Object, TestSerdeContext> resolveCodec(StandardSerdeProperties content, S3CodecKey codecKey) {
        StandardSerdeProperties effectiveContent = codecKey.effectiveContent(content);
        if (codecKey.charset() != null) {
            return charsetCodec(effectiveContent, codecKey.charset());
        }
        return serdeManager.resolveCodec(effectiveContent, Object.class, null);
    }

    private SerdeCodec<Object, TestSerdeContext> charsetCodec(StandardSerdeProperties content, Charset charset) {
        SerdeCodec<Object, TestSerdeContext> source = new S3CharsetCodec(charset);
        return new ConverterSerdeCodec<>(
                serdeManager.adapt(source, content, Object.class, ByteBuffer.class, TestSerdeContext.class, null),
                serdeManager.adapt(source, content, ByteBuffer.class, Object.class, TestSerdeContext.class, null));
    }
}
