package io.github.dimkich.integration.testing.web.dispatch;

import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * Maps an HTTP {@code Content-Type} to the name of the serde provider that reads or writes the
 * body. Parameters such as {@code charset} are ignored; vendor suffixes ({@code +json},
 * {@code +xml}, {@code +yaml}) are supported.
 */
@UtilityClass
final class WebContentType {
    static final String FORM = "form-urlencoded";

    /**
     * Returns the serde provider for the given content type.
     *
     * @param contentType content type header value, may be {@code null}
     * @return provider name, or {@code null} when the content type is not recognized
     */
    static String provider(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return null;
        }
        int parameter = contentType.indexOf(';');
        String mediaType = (parameter < 0 ? contentType : contentType.substring(0, parameter))
                .trim().toLowerCase(Locale.ROOT);
        if (mediaType.isEmpty()) {
            return null;
        }
        if (mediaType.endsWith("+json")) {
            return "json";
        }
        if (mediaType.endsWith("+xml")) {
            return "xml";
        }
        if (mediaType.endsWith("+yaml")) {
            return "yaml";
        }
        return switch (mediaType) {
            case "application/json", "text/json" -> "json";
            case "application/xml", "text/xml" -> "xml";
            case "application/yaml", "application/x-yaml", "text/yaml", "text/x-yaml" -> "yaml";
            case "application/x-www-form-urlencoded" -> FORM;
            case "application/octet-stream" -> "bytes";
            default -> mediaType.startsWith("text/") ? "string" : null;
        };
    }
}
