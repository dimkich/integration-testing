package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;

import java.net.HttpCookie;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Minimal cookie store shared by all requests of the test client. Cookies set by the system under
 * test are sent back on ordinary requests, SSE subscriptions and WebSocket handshakes, so a test
 * can log in with a normal request and then open a streaming connection.
 * <p>
 * Domain and path attributes are ignored: the store is scoped to one test client and one system
 * under test.
 */
@Slf4j
public class TestCookieStore {
    private final Map<String, String> cookies = new ConcurrentHashMap<>();
    /**
     * Serialized {@code Cookie} header value, invalidated on every change of the store. Built
     * lazily, so a client that never receives cookies does not pay for it.
     */
    private volatile String cookieHeader;

    /**
     * Adds the stored cookies to the request headers unless the request already has a
     * {@code Cookie} header.
     *
     * @param headers request headers
     */
    public void apply(HttpHeaders headers) {
        String value = cookieHeaderValue();
        if (value == null || !BootHttpHeaders.values(headers, HttpHeaders.COOKIE).isEmpty()) {
            return;
        }
        headers.add(HttpHeaders.COOKIE, value);
    }

    private String cookieHeaderValue() {
        String value = cookieHeader;
        if (value != null) {
            return value;
        }
        if (cookies.isEmpty()) {
            return null;
        }
        value = cookies.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("; "));
        cookieHeader = value;
        return value;
    }

    /**
     * Stores cookies from the response headers.
     *
     * @param responseHeaders response headers
     */
    public void store(HttpHeaders responseHeaders) {
        List<String> setCookies = BootHttpHeaders.values(responseHeaders, HttpHeaders.SET_COOKIE);
        if (setCookies.isEmpty()) {
            return;
        }
        for (String setCookie : setCookies) {
            try {
                for (HttpCookie cookie : HttpCookie.parse(setCookie)) {
                    if (cookie.hasExpired()) {
                        cookies.remove(cookie.getName());
                    } else {
                        cookies.put(cookie.getName(), cookie.getValue());
                    }
                }
            } catch (IllegalArgumentException e) {
                log.debug("Ignoring invalid Set-Cookie header: {}", setCookie, e);
            }
        }
        cookieHeader = null;
    }

    /**
     * Clears all stored cookies.
     */
    public void clear() {
        cookies.clear();
        cookieHeader = null;
    }
}
