package io.github.dimkich.integration.testing.web.boot;

import lombok.experimental.UtilityClass;
import org.springframework.http.HttpHeaders;

import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Cross-version helpers for {@link HttpHeaders}.
 * <p>
 * Spring Framework 6 implements {@code MultiValueMap}, while Spring Framework 7 does not and
 * changes some method descriptors. These helpers use only methods with stable signatures, so the
 * same bytecode works with both versions.
 */
@UtilityClass
public final class BootHttpHeaders {

    /**
     * Returns all values of a header.
     *
     * @param headers headers to read
     * @param name    header name
     * @return header values, or an empty list when the header is absent
     */
    public static List<String> values(HttpHeaders headers, String name) {
        // Spring Framework 6 returns null, but its 6.0 signatures do not declare it.
        return Objects.requireNonNullElse(headers.getValuesAsList(name), List.of());
    }

    /**
     * Copies all headers into the target without replacing existing values.
     *
     * @param source headers to copy
     * @param target target headers
     */
    public static void copy(HttpHeaders source, HttpHeaders target) {
        source.forEach(target::addAll);
    }

    /**
     * Converts headers to a mutable multi-value map.
     *
     * @param headers headers to convert
     * @return map with the same header values
     */
    // HttpHeaders is not a Map on Spring Framework 7, so Map.putAll cannot be used here.
    @SuppressWarnings("UseBulkOperation")
    public static Map<String, List<String>> toMap(HttpHeaders headers) {
        Map<String, List<String>> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach(map::put);
        return map;
    }

    /**
     * Copies headers into a multi-value map accepted by Spring Framework 6 and 7 alike.
     *
     * @param headers headers to convert
     * @return multi-value map with the same header values
     */
    public static MultiValueMap<String, String> asMultiValueMap(HttpHeaders headers) {
        MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
        headers.forEach(map::addAll);
        return map;
    }

    /**
     * Replaces the target headers with the given multi-value map.
     *
     * @param target headers to replace
     * @param values new header values
     */
    public static void replace(HttpHeaders target, Map<String, List<String>> values) {
        target.clear();
        values.forEach(target::addAll);
    }
}
