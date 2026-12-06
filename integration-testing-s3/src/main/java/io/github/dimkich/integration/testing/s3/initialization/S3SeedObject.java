package io.github.dimkich.integration.testing.s3.initialization;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.s3.util.S3ContentTypes;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.IOException;
import java.util.function.Function;

/**
 * One object seeded into a bucket by {@link S3StorageInit}.
 * <p>
 * The key is declared by the {@code key} attribute; the bucket is declared once by the enclosing
 * {@link S3SeedBucket}. The body is described by the nested {@code <content>} element, so metadata
 * such as the content type and the source file stay close to the content and do not widen the
 * {@code <object>} tag:
 * <pre>{@code
 * <object key="in/order.json">
 *     <content contentType="application/json" type="LinkedHashMap">
 *         <id>order-1</id>
 *         <customer>Anton</customer>
 *     </content>
 * </object>
 * }</pre>
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode
public class S3SeedObject {

    /** Object key inside the bucket. */
    @JacksonXmlProperty(isAttribute = true)
    private String key;

    /** Object body: inline content or a classpath resource. */
    private S3SeedContent content;

    /**
     * Returns the object body: the classpath resource when {@code file} is set, empty bytes for
     * an absent body, or the inline content serialized by the given serializer.
     *
     * @param serializer serializes inline content in the format of the object
     * @return raw object bytes
     * @throws IOException when the classpath resource cannot be read
     */
    public byte[] body(Function<Object, byte[]> serializer) throws IOException {
        return content == null ? new byte[0] : content.body(serializer);
    }

    /**
     * Returns the content type of the object: the configured value wins, then the type implied
     * by the key extension, then {@code text/plain}.
     *
     * @return content type sent with the upload
     */
    public String resolveContentType() {
        return content == null ? S3ContentTypes.contentTypeOrDefault(key) : content.resolveContentType(key);
    }
}
