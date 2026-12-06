package io.github.dimkich.integration.testing.s3.util;

import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static java.util.Map.entry;

/**
 * Maps S3 object metadata to the name of the serde provider that reads the object body.
 * <p>
 * A structured {@code Content-Type} wins: it is what the S3 client declared and what another
 * client would see. When the content type does not define a format (for example
 * {@code application/octet-stream} or no type at all), the key extension is used, so a file
 * named {@code order.json} is still read as JSON. A binary content type or a binary key
 * extension selects {@code bytes}; text types fall back to {@code string}. Parameters such as
 * {@code charset=UTF-8} are ignored for format inference, but the charset is used by the string
 * codec when it is not UTF-8. Vendor suffixes ({@code +json}, {@code +xml}, {@code +yaml}) are
 * supported.
 */
@UtilityClass
public class S3ContentTypes {

    /** Provider name of a JSON body. */
    public static final String JSON = "json";

    /** Provider name of an XML body. */
    public static final String XML = "xml";

    /** Provider name of a YAML body. */
    public static final String YAML = "yaml";

    /** Provider name of a plain text body. */
    public static final String STRING = "string";

    /** Provider name of a raw binary body. */
    public static final String BYTES = "bytes";

    /** Content type used when neither the metadata nor the key defines a format. */
    public static final String DEFAULT_CONTENT_TYPE = "text/plain";

    private static final Map<String, String> STRUCTURED_MEDIA_TYPES = Map.ofEntries(
            entry("application/json", JSON),
            entry("text/json", JSON),
            entry("application/xml", XML),
            entry("text/xml", XML),
            entry("application/yaml", YAML),
            entry("application/x-yaml", YAML),
            entry("text/yaml", YAML),
            entry("text/x-yaml", YAML));

    private static final Set<String> BINARY_MEDIA_TYPES = Set.of(
            "application/octet-stream",
            "binary/octet-stream",
            "application/pdf",
            "application/zip",
            "application/gzip",
            "application/x-gzip",
            "application/x-tar",
            "application/x-7z-compressed",
            "application/x-rar-compressed",
            "application/x-bzip2",
            "application/x-xz",
            "application/wasm",
            "application/x-protobuf",
            "application/x-msgpack",
            "application/cbor");

    private static final Set<String> BINARY_MEDIA_PREFIXES = Set.of(
            "image/",
            "audio/",
            "video/",
            "font/",
            "application/vnd.");

    private static final Map<String, ExtensionType> EXTENSIONS = Map.ofEntries(
            entry("json", new ExtensionType(JSON, "application/json")),
            entry("xml", new ExtensionType(XML, "application/xml")),
            entry("yaml", new ExtensionType(YAML, "application/yaml")),
            entry("yml", new ExtensionType(YAML, "application/yaml")),
            entry("bin", new ExtensionType(BYTES, "application/octet-stream")),
            entry("png", new ExtensionType(BYTES, "image/png")),
            entry("jpg", new ExtensionType(BYTES, "image/jpeg")),
            entry("jpeg", new ExtensionType(BYTES, "image/jpeg")),
            entry("gif", new ExtensionType(BYTES, "image/gif")),
            entry("bmp", new ExtensionType(BYTES, "image/bmp")),
            entry("webp", new ExtensionType(BYTES, "image/webp")),
            entry("ico", new ExtensionType(BYTES, "image/x-icon")),
            entry("tif", new ExtensionType(BYTES, "image/tiff")),
            entry("tiff", new ExtensionType(BYTES, "image/tiff")),
            entry("pdf", new ExtensionType(BYTES, "application/pdf")),
            entry("zip", new ExtensionType(BYTES, "application/zip")),
            entry("gz", new ExtensionType(BYTES, "application/gzip")),
            entry("tar", new ExtensionType(BYTES, "application/x-tar")),
            entry("7z", new ExtensionType(BYTES, "application/x-7z-compressed")),
            entry("rar", new ExtensionType(BYTES, "application/x-rar-compressed")),
            entry("jar", new ExtensionType(BYTES, "application/java-archive")),
            entry("class", new ExtensionType(BYTES, "application/java-vm")),
            entry("exe", new ExtensionType(BYTES, "application/vnd.microsoft.portable-executable")),
            entry("dll", new ExtensionType(BYTES, "application/vnd.microsoft.portable-executable")),
            entry("so", new ExtensionType(BYTES, "application/octet-stream")));

    private record ExtensionType(String format, String contentType) {
    }

    /**
     * Resolves the serde provider of an object body.
     * <p>
     * Structured content types and key extensions are checked before the generic binary and text
     * types, so an object named {@code order.json} uploaded as {@code application/octet-stream}
     * is still read as JSON.
     *
     * @param contentType content type returned by S3, may be {@code null}
     * @param key         object key used as a fallback source of the extension
     * @return provider name, or {@code null} when neither the content type nor the key
     * defines a format
     */
    public static String format(String contentType, String key) {
        String mediaType = mediaType(contentType);
        String byContentType = mediaTypeFormat(mediaType);
        if (byContentType != null) {
            return byContentType;
        }
        String byKey = keyFormat(key);
        if (byKey != null) {
            return byKey;
        }
        if (isBinaryMediaType(mediaType)) {
            return BYTES;
        }
        return mediaType != null && mediaType.startsWith("text/") ? STRING : null;
    }

    /**
     * Returns the content type that corresponds to the key extension.
     *
     * @param key object key
     * @return a content type, or {@code null} when the extension is not recognized
     */
    public static String contentType(String key) {
        ExtensionType type = extensionType(key);
        return null == type ? null : type.contentType();
    }

    /**
     * Returns the content type that corresponds to the key extension, falling back to
     * {@link #DEFAULT_CONTENT_TYPE}.
     *
     * @param key object key
     * @return a content type, never {@code null}
     */
    public static String contentTypeOrDefault(String key) {
        String contentType = contentType(key);
        return contentType == null ? DEFAULT_CONTENT_TYPE : contentType;
    }

    /**
     * Returns the non-UTF-8 charset declared by a content type. UTF-8 and US-ASCII are the
     * defaults of the string codec, so they return {@code null}.
     *
     * @param contentType content type, may be {@code null}
     * @return explicit charset, or {@code null} when the default should be used
     * @throws IllegalArgumentException when the charset name is invalid or unsupported
     */
    public static Charset charset(String contentType) {
        if (false == StringUtils.hasText(contentType)) {
            return null;
        }
        int parameter = contentType.indexOf(';');
        if (parameter < 0) {
            return null;
        }
        int length = contentType.length();
        int from = parameter + 1;
        while (from < length) {
            int to = contentType.indexOf(';', from);
            if (to < 0) {
                to = length;
            }
            int separator = contentType.indexOf('=', from);
            if (separator >= 0 && separator < to) {
                String name = contentType.substring(from, separator).trim();
                if ("charset".equalsIgnoreCase(name)) {
                    String value = contentType.substring(separator + 1, to).trim();
                    if (value.length() >= 2 && value.charAt(0) == '"'
                            && value.charAt(value.length() - 1) == '"') {
                        value = value.substring(1, value.length() - 1);
                    }
                    if (false == StringUtils.hasText(value)) {
                        return null;
                    }
                    Charset charset;
                    try {
                        charset = Charset.forName(value);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Unsupported charset '" + value
                                + "' in content type '" + contentType + "'", e);
                    }
                    return StandardCharsets.UTF_8.equals(charset) || StandardCharsets.US_ASCII.equals(charset)
                            ? null : charset;
                }
            }
            if (to == length) {
                break;
            }
            from = to + 1;
        }
        return null;
    }

    private static String mediaTypeFormat(String mediaType) {
        if (mediaType == null) {
            return null;
        }
        if (mediaType.endsWith("+json")) {
            return JSON;
        }
        if (mediaType.endsWith("+xml")) {
            return XML;
        }
        if (mediaType.endsWith("+yaml")) {
            return YAML;
        }
        return STRUCTURED_MEDIA_TYPES.get(mediaType);
    }

    private static boolean isBinaryMediaType(String mediaType) {
        if (mediaType == null) {
            return false;
        }
        if (BINARY_MEDIA_TYPES.contains(mediaType)) {
            return true;
        }
        for (String prefix : BINARY_MEDIA_PREFIXES) {
            if (mediaType.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String keyFormat(String key) {
        ExtensionType type = extensionType(key);
        return null == type ? null : type.format();
    }

    private static ExtensionType extensionType(String key) {
        String extension = extension(key);
        return null == extension ? null : EXTENSIONS.get(extension);
    }

    private static String extension(String key) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        int dot = key.lastIndexOf('.');
        if (dot < 0 || dot == key.length() - 1) {
            return null;
        }
        return key.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String mediaType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return null;
        }
        int parameter = contentType.indexOf(';');
        String mediaType = (parameter < 0 ? contentType : contentType.substring(0, parameter))
                .trim().toLowerCase(Locale.ROOT);
        return mediaType.isEmpty() ? null : mediaType;
    }
}
