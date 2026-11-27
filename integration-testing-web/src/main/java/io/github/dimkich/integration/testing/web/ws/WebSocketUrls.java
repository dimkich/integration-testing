package io.github.dimkich.integration.testing.web.ws;

import lombok.experimental.UtilityClass;

import java.net.URI;

/**
 * Converts HTTP URLs of the embedded server to WebSocket URLs.
 */
@UtilityClass
final class WebSocketUrls {

    /**
     * Converts an HTTP URL to a WebSocket URL.
     *
     * @param url URL with the {@code http} or {@code https} scheme
     * @return URL with the {@code ws} or {@code wss} scheme
     */
    @SuppressWarnings("HttpUrlsUsage")
    static String fromHttpUrl(String url) {
        if (url.regionMatches(true, 0, "https://", 0, 8)) {
            return "wss://" + url.substring(8);
        }
        if (url.regionMatches(true, 0, "http://", 0, 7)) {
            return "ws://" + url.substring(7);
        }
        return url;
    }

    /**
     * Converts an HTTP URI to a WebSocket URI.
     *
     * @param uri HTTP URI
     * @return WebSocket URI, or the original URI when its scheme is neither HTTP nor HTTPS
     */
    static URI fromHttpUri(URI uri) {
        String converted = fromHttpUrl(uri.toString());
        return converted.equals(uri.toString()) ? uri : URI.create(converted);
    }
}
