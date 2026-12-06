package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.s3.util.S3ContentTypes;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;

import java.nio.charset.Charset;

/**
 * Codec cache key resolved from a key configuration and an object content type.
 *
 * @param configId matched configuration identifier
 * @param type     effective serde source type: a provider name, a fully qualified codec class, or
 *                 {@code null} for a configured {@code beanRef}
 * @param charset  explicit text charset, or {@code null}
 */
record S3CodecKey(int configId, String type, Charset charset) {

    /**
     * Resolves the effective codec inputs of an object.
     *
     * @param config      matched key configuration
     * @param key         object key used to infer the format
     * @param contentType content type returned by S3, may be {@code null}
     * @return codec cache key
     */
    static S3CodecKey of(S3KeyConfig config, String key, String contentType) {
        String type = effectiveType(config, key, contentType);
        Charset charset = effectiveCharset(config, type, contentType);
        return new S3CodecKey(config.id(), type, charset);
    }

    /**
     * Returns the serde configuration with the effective source type applied.
     * <p>
     * The key already holds the effective type, so the resolver does not repeat the
     * {@code type}/{@code beanRef} decision. A {@code null} type means the source is a configured
     * bean, and the configuration is used as is.
     *
     * @param configured configuration of the matched key pattern
     * @return configuration with the effective source type
     */
    StandardSerdeProperties effectiveContent(StandardSerdeProperties configured) {
        if (type == null || type.equals(configured.getType())) {
            return configured;
        }
        return configured.toBuilder().type(type).build();
    }

    private static String effectiveType(S3KeyConfig config, String key, String contentType) {
        StandardSerdeProperties properties = config.content();
        if (properties.hasBeanRef()) {
            return null;
        }
        if (properties.hasType()) {
            return properties.getType();
        }
        String format = S3ContentTypes.format(contentType, key);
        return null == format ? S3ContentTypes.STRING : format;
    }

    private static Charset effectiveCharset(S3KeyConfig config, String type, String contentType) {
        StandardSerdeProperties properties = config.content();
        return !properties.hasBeanRef() && S3ContentTypes.STRING.equals(type)
                ? S3ContentTypes.charset(contentType) : null;
    }
}
