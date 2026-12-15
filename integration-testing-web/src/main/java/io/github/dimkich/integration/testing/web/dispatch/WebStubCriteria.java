package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import io.github.dimkich.integration.testing.web.stub.WebStubRequest;
import io.netty.handler.codec.http.QueryStringDecoder;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Request criteria of a web stub; the library compiles them once when the stub becomes active.
 * <p>
 * The criteria parse the URL, decode the query string and recognize the AntPath pattern here, so
 * matching compares prepared values only. The criteria share the declared headers and body with the
 * stub declaration and do not copy them.
 *
 * @param name        server name, may be {@code null}
 * @param method      declared HTTP method, may be {@code null}
 * @param path        compiled path pattern, or {@code null} when any path matches
 * @param query       decoded query parameters, or {@code null} when any query matches
 * @param headers     declared headers, or {@code null}
 * @param body        declared body, or {@code null}
 * @param exactPath   path that can be used as an exact routing key, or {@code null}
 */
record WebStubCriteria(String name, String method, PathPattern path, Map<String, List<String>> query,
                       Map<String, List<String>> headers, Object body, String exactPath) {

    /**
     * Compiles the criteria of a stub declaration.
     *
     * @param stub stub declaration
     * @return compiled criteria
     */
    static WebStubCriteria of(WebStubCall stub) {
        String name = stub.getName();
        WebStubRequest request = stub.getRequest();
        if (stub.isAnyArgs() || request == null) {
            return new WebStubCriteria(name, null, null, null, null, null, null);
        }
        URI url = request.getUrl();
        String rawPath = url == null ? null : url.getPath();
        PathPattern path = rawPath == null || rawPath.isEmpty() ? null : PathPattern.of(rawPath);
        String exactPath = path == null || path.isExact() ? rawPath : null;
        if (exactPath != null && exactPath.isEmpty()) {
            exactPath = null;
        }
        return new WebStubCriteria(name, request.getMethod(), path, query(url), request.getHeaders(),
                request.getBody(), exactPath);
    }

    private static Map<String, List<String>> query(URI url) {
        String rawQuery = url == null ? null : url.getRawQuery();
        if (!StringUtils.hasText(rawQuery)) {
            return null;
        }
        return new QueryStringDecoder("?" + rawQuery).parameters();
    }
}
