package io.github.dimkich.integration.testing.web.client;

import lombok.experimental.UtilityClass;
import org.springframework.http.HttpHeaders;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Header handling of the JDK HTTP client.
 * <p>
 * The JDK client manages some headers itself, so they must not be copied from a test request.
 * It also returns header names in lower case, while XML test data uses the usual capitalisation.
 * Both rules are shared by ordinary requests, SSE subscriptions and WebSocket handshakes.
 */
@UtilityClass
class JdkHttpHeaders {
    private static final Set<String> RESTRICTED_HEADERS = restrictedHeaders();
    private static final Set<String> WEBSOCKET_RESTRICTED_HEADERS = websocketRestrictedHeaders();
    private static final Map<String, String> CANONICAL_HEADERS = canonicalHeaders();
    private static final Map<String, String> UPPERCASE_SEGMENTS = Map.ofEntries(
            Map.entry("etag", "ETag"),
            Map.entry("www", "WWW"),
            Map.entry("xss", "XSS"),
            Map.entry("te", "TE"),
            Map.entry("dnt", "DNT"),
            Map.entry("md5", "MD5"),
            Map.entry("id", "ID"),
            Map.entry("url", "URL"),
            Map.entry("uri", "URI"),
            Map.entry("api", "API"),
            Map.entry("http", "HTTP"),
            Map.entry("https", "HTTPS"),
            Map.entry("csp", "CSP"));

    /**
     * Copies prepared headers into an {@code HttpRequest.Builder}, skipping headers managed by
     * the transport.
     *
     * @param builder request builder
     * @param headers prepared headers
     */
    static void apply(HttpRequest.Builder builder, HttpHeaders headers) {
        headers.forEach((name, values) -> {
            if (isRestrictedHeader(name)) {
                return;
            }
            for (String value : values) {
                builder.header(name, value);
            }
        });
    }

    /**
     * Copies prepared headers into a WebSocket handshake builder, skipping headers managed by
     * the transport and the WebSocket protocol.
     *
     * @param builder handshake builder
     * @param headers prepared headers
     */
    static void applyWebSocket(WebSocket.Builder builder, HttpHeaders headers) {
        headers.forEach((name, values) -> {
            if (WEBSOCKET_RESTRICTED_HEADERS.contains(name)) {
                return;
            }
            for (String value : values) {
                builder.header(name, value);
            }
        });
    }

    /**
     * Checks whether the header is managed by the JDK client and must not be set by the test.
     *
     * @param name header name
     * @return {@code true} when the header is restricted
     */
    static boolean isRestrictedHeader(String name) {
        return RESTRICTED_HEADERS.contains(name);
    }

    /**
     * Converts JDK response headers into Spring headers with their usual capitalisation.
     *
     * @param response JDK response
     * @return converted headers
     */
    static HttpHeaders toSpringHeaders(HttpResponse<?> response) {
        HttpHeaders headers = new HttpHeaders();
        response.headers().map().forEach((name, values) -> {
            if (!name.startsWith(":")) {
                headers.addAll(canonicalHeaderName(name), values);
            }
        });
        return headers;
    }

    /**
     * Returns the usual capitalisation of a header name returned by the JDK client in lower case.
     * Known headers take their name from {@link HttpHeaders} constants. Known abbreviations such
     * as {@code ETag}, {@code WWW} and {@code XSS} keep their upper-case form; other names are
     * capitalised word by word.
     *
     * @param name lower-case header name
     * @return canonical header name
     */
    static String canonicalHeaderName(String name) {
        String canonical = CANONICAL_HEADERS.get(name);
        if (canonical != null) {
            return canonical;
        }
        canonical = CANONICAL_HEADERS.get(name.toLowerCase(Locale.ROOT));
        if (canonical != null) {
            return canonical;
        }
        String[] segments = name.split("-");
        StringBuilder result = new StringBuilder(name.length());
        for (String segment : segments) {
            if (!result.isEmpty()) {
                result.append('-');
            }
            String special = UPPERCASE_SEGMENTS.get(segment.toLowerCase(Locale.ROOT));
            if (special != null) {
                result.append(special);
            } else if (!segment.isEmpty()) {
                result.append(Character.toUpperCase(segment.charAt(0)))
                        .append(segment.substring(1));
            }
        }
        return result.toString();
    }

    private static Set<String> restrictedHeaders() {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.add("connection");
        names.add("content-length");
        names.add("expect");
        names.add("host");
        names.add("upgrade");
        names.add("transfer-encoding");
        return names;
    }

    private static Set<String> websocketRestrictedHeaders() {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.add("connection");
        names.add("content-length");
        names.add("expect");
        names.add("host");
        names.add("upgrade");
        names.add("sec-websocket-key");
        names.add("sec-websocket-version");
        names.add("sec-websocket-extensions");
        names.add("sec-websocket-protocol");
        return names;
    }

    private static Map<String, String> canonicalHeaders() {
        Map<String, String> names = new HashMap<>();
        for (Field field : HttpHeaders.class.getFields()) {
            if (field.getType() != String.class || !Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            try {
                String value = (String) field.get(null);
                names.put(value.toLowerCase(Locale.ROOT), value);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Failed to read header constant " + field.getName(), e);
            }
        }
        return names;
    }
}
