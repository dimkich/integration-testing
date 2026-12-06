package io.github.dimkich.integration.testing.s3.initialization;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlText;
import io.github.dimkich.integration.testing.format.common.polymorphic.unwrapped.UnwrappedTypeProperty;
import io.github.dimkich.integration.testing.s3.util.S3ContentTypes;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.Function;

/**
 * Body of one object seeded by {@link S3StorageInit}.
 * <p>
 * The body is either inline content or a classpath resource ({@code file}). The resource provides
 * raw bytes, so XML, JSON and binary fixtures need no escaping inside the test XML. The content
 * serde of the object serializes inline content: the key pattern and the content type define the
 * format in the same way as they do on read. A plain text body holds a string; the {@code type}
 * attribute of {@code <content>} declares the structured value type:
 * <pre>{@code
 * <content contentType="application/json" type="LinkedHashMap">
 *     <id>order-1</id>
 *     <customer>Anton</customer>
 * </content>
 * }</pre>
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode
@NoArgsConstructor
public class S3SeedContent {

    /** Content type sent with the upload; defaults to the type implied by the key. */
    @JacksonXmlProperty(isAttribute = true)
    private String contentType;

    /** Classpath resource with the object body. */
    @JacksonXmlProperty(isAttribute = true)
    private String file;

    /** Inline object body serialized by the content serde. */
    @JacksonXmlText
    @UnwrappedTypeProperty("type")
    private Object value;

    /**
     * Creates a body from plain text. Jackson XML reports a {@code <content>} element without
     * attributes as a string rather than an object, so this delegating creator keeps the plain
     * text form working.
     *
     * @param value inline text body
     */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public S3SeedContent(String value) {
        this.value = value == null || value.isEmpty() ? null : value;
    }

    /**
     * Returns the object body: the classpath resource when {@link #file} is set, empty bytes for
     * an absent inline content, or the inline content serialized by the given serializer.
     *
     * @param serializer serializes inline content in the format of the object
     * @return raw object bytes
     * @throws IOException when the classpath resource cannot be read
     */
    public byte[] body(Function<Object, byte[]> serializer) throws IOException {
        if (StringUtils.hasText(file)) {
            try (InputStream inputStream = new ClassPathResource(file).getInputStream()) {
                return inputStream.readAllBytes();
            }
        }
        return value == null ? new byte[0] : serializer.apply(value);
    }

    /**
     * Returns the content type of the object: the configured value wins, then the type implied
     * by the key extension, then {@code text/plain}.
     *
     * @param key object key used as a fallback source of the extension
     * @return content type sent with the upload
     */
    public String resolveContentType(String key) {
        if (StringUtils.hasText(contentType)) {
            return contentType;
        }
        return S3ContentTypes.contentTypeOrDefault(key);
    }
}
