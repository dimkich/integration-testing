package io.github.dimkich.integration.testing.s3.util;

import lombok.experimental.UtilityClass;
import org.springframework.util.DigestUtils;

/**
 * Helpers for S3 ETags.
 */
@UtilityClass
public class S3Etags {

    /**
     * Removes the quotes around an ETag returned by S3.
     *
     * @param etag raw ETag, may be {@code null}
     * @return ETag without quotes, or {@code null}
     */
    public static String normalize(String etag) {
        if (etag == null) {
            return null;
        }
        if (etag.length() >= 2 && etag.charAt(0) == '"' && etag.charAt(etag.length() - 1) == '"') {
            return etag.substring(1, etag.length() - 1);
        }
        return etag;
    }

    /**
     * Returns the MD5 of an object body. A single-part upload reports this value as its ETag, so
     * a matching ETag together with a matching size proves that S3 already stores the seed
     * content. An ETag in another format (encryption, multipart) simply makes the caller upload
     * the object again.
     *
     * @param bytes object body
     * @return lowercase hexadecimal MD5
     */
    public static String md5(byte[] bytes) {
        return DigestUtils.md5DigestAsHex(bytes);
    }
}
