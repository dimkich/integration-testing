package io.github.dimkich.integration.testing.s3.initialization;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Seeds objects into the managed buckets of one connection.
 * <p>
 * A declaration defines the complete content of the connection buckets: at a test case boundary
 * the framework creates the declared buckets, uploads the declared objects and deletes every other
 * object and discovered bucket, so the storage matches the declarations. A bucket group without
 * objects declares an empty bucket. A test part only adds the buckets and objects declared by that
 * part and never deletes anything, because parts are applied on top of the current state. An empty
 * declaration declares empty managed buckets.
 * <p>
 * Example:
 * <pre>{@code
 * <init type="S3StorageInit" name="s3">
 *     <bucket name="test-bucket">
 *         <object key="in/a.txt">
 *             <content>hello</content>
 *         </object>
 *         <object key="in/b.xml">
 *             <content file="fixtures/b.xml" contentType="application/xml"/>
 *         </object>
 *     </bucket>
 * </init>
 * }</pre>
 */
@Getter
@Setter
@ToString
public class S3StorageInit extends TestInit {

    /** Connection and storage name used when the init does not declare one. */
    private static final String DEFAULT_NAME = "s3";

    /** Logical connection and storage name. Defaults to {@code s3}. */
    @JacksonXmlProperty(isAttribute = true)
    private String name = DEFAULT_NAME;

    /** Buckets with objects to upload. */
    @JacksonXmlElementWrapper(useWrapping = false)
    @JacksonXmlProperty(localName = "bucket")
    private List<S3SeedBucket> buckets;

    /**
     * Returns the connection and storage name, never {@code null}.
     *
     * @return connection and storage name
     */
    public String resolveName() {
        return StringUtils.hasText(name) ? name : DEFAULT_NAME;
    }
}
