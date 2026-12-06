package io.github.dimkich.integration.testing.s3.initialization;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Group of objects seeded into one S3 bucket by {@link S3StorageInit}.
 * <p>
 * The bucket name is declared once, so every object in the group carries only its key. A group
 * without objects declares the bucket itself, so a configured or discovered bucket can be kept
 * empty. An absent name selects the connection default bucket, then the first configured bucket:
 * <pre>{@code
 * <bucket name="test-bucket">
 *     <object key="in/a.txt">
 *         <content>hello</content>
 *     </object>
 * </bucket>
 * }</pre>
 */
@Getter
@Setter
@ToString
public class S3SeedBucket {

    /** Target bucket; when absent, the connection resolves the default bucket. */
    @JacksonXmlProperty(isAttribute = true)
    private String name;

    /** Objects uploaded into this bucket. */
    @JacksonXmlElementWrapper(useWrapping = false)
    @JacksonXmlProperty(localName = "object")
    private List<S3SeedObject> objects;

    /**
     * Returns the identity of a seed object in this bucket; an empty bucket stays {@code null}
     * until the connection resolves the default.
     *
     * @param object object seeded into this bucket
     * @return object identity
     */
    public S3ObjectId objectId(S3SeedObject object) {
        return new S3ObjectId(StringUtils.hasText(name) ? name : null, object.getKey());
    }
}
