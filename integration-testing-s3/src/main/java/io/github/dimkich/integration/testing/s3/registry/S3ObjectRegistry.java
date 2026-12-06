package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import lombok.RequiredArgsConstructor;

/**
 * Reads and writes object bodies of one connection.
 * <p>
 * The registry is a small facade over two collaborators: {@link S3KeyConfigResolver} selects the
 * key pattern, and {@link S3CodecResolver} resolves and caches the codec. Callers work with object
 * identities and raw bytes; the pattern trie, provider types and codec cache stay internal.
 */
@RequiredArgsConstructor
public class S3ObjectRegistry {

    private final S3KeyConfigResolver configs;
    private final S3CodecResolver codecs;

    /**
     * Reads an object body: deserializes it and removes the excluded fields.
     *
     * @param id          object identity
     * @param contentType content type returned by S3, may be {@code null}
     * @param data        raw object bytes, may be {@code null}
     * @return deserialized content
     */
    public Object read(S3ObjectId id, String contentType, byte[] data) {
        return codecs.metadata(configs.resolve(id.bucket(), id.key()), id.key(), contentType)
                .read(data);
    }

    /**
     * Serializes a Java object into raw bytes for upload to S3.
     *
     * @param id          object identity
     * @param contentType content type sent with the upload, may be {@code null}
     * @param value       value to serialize, may be {@code null}
     * @return serialized bytes
     */
    public byte[] write(S3ObjectId id, String contentType, Object value) {
        return codecs.metadata(configs.resolve(id.bucket(), id.key()), id.key(), contentType)
                .write(value);
    }
}
