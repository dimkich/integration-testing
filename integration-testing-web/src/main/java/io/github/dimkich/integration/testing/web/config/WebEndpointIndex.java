package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.web.dispatch.PathPattern;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Immutable snapshot of the endpoints declared for one server. The index separates endpoint
 * configuration lookup from the server lifecycle and from serde conversion. Method-specific
 * overrides are merged once, when the index is built.
 */
public final class WebEndpointIndex {
    private static final WebEndpointIndex EMPTY = new WebEndpointIndex(Map.of(), List.of(), Map.of(), Map.of());

    private final Map<String, IndexedHttpEndpoint> exactHttp;
    private final List<IndexedHttpEndpoint> patternHttp;
    private final Map<String, WebSocketProperties> webSockets;
    private final Map<String, SseProperties> sse;

    private WebEndpointIndex(Map<String, IndexedHttpEndpoint> exactHttp, List<IndexedHttpEndpoint> patternHttp,
                             Map<String, WebSocketProperties> webSockets, Map<String, SseProperties> sse) {
        this.exactHttp = exactHttp;
        this.patternHttp = patternHttp;
        this.webSockets = webSockets;
        this.sse = sse;
    }

    /**
     * Builds an index for the given validated server configuration.
     *
     * @param properties server configuration after validation
     * @return endpoint index, never {@code null}
     */
    public static WebEndpointIndex of(WebServerProperties properties) {
        Map<String, IndexedHttpEndpoint> exactHttp = new HashMap<>();
        List<IndexedHttpEndpoint> patternHttp = new ArrayList<>();
        int order = 0;
        for (HttpEndpointProperties endpoint : properties.getHttp()) {
            PathPattern path = PathPattern.of(endpoint.getPath());
            IndexedHttpEndpoint indexed = new IndexedHttpEndpoint(order++, toEndpoint(endpoint), path,
                    methodEndpoints(endpoint));
            if (path.isExact()) {
                exactHttp.put(endpoint.getPath(), indexed);
            } else {
                patternHttp.add(indexed);
            }
        }
        return new WebEndpointIndex(exactHttp, patternHttp, byPath(properties.getWebsockets()),
                byPath(properties.getSse()));
    }

    private static HttpEndpoint toEndpoint(HttpEndpointProperties config) {
        return new HttpEndpoint(config.getRequest(), config.getResponse(), config.getExcludedFields());
    }

    private static <T extends EndpointProperties> Map<String, T> byPath(List<T> endpoints) {
        Map<String, T> result = new HashMap<>();
        for (T endpoint : endpoints) {
            result.put(endpoint.getPath(), endpoint);
        }
        return result;
    }

    /**
     * Returns an empty index.
     *
     * @return empty index
     */
    public static WebEndpointIndex empty() {
        return EMPTY;
    }

    /**
     * Resolves the configuration of an HTTP endpoint for the path and method.
     *
     * @param path   request path
     * @param method HTTP method name
     * @return endpoint configuration, or empty when the endpoint is not declared
     */
    public Optional<HttpEndpoint> http(String path, String method) {
        return Optional.ofNullable(findHttpEndpoint(path, method));
    }

    /**
     * Returns whether an HTTP endpoint is declared for the path and method.
     *
     * @param path   request path
     * @param method HTTP method name
     * @return {@code true} when the endpoint exists
     */
    public boolean hasHttp(String path, String method) {
        return findHttpEndpoint(path, method) != null;
    }

    /**
     * Returns the WebSocket endpoint declared for the exact path.
     *
     * @param path request path
     * @return endpoint configuration or {@code null}
     */
    public WebSocketProperties webSocket(String path) {
        return webSockets.get(path);
    }

    /**
     * Returns the SSE endpoint declared for the exact path.
     *
     * @param path request path
     * @return endpoint configuration or {@code null}
     */
    public SseProperties sse(String path) {
        return sse.get(path);
    }

    private HttpEndpoint findHttpEndpoint(String path, String method) {
        IndexedHttpEndpoint endpoint = findHttp(path);
        return endpoint == null ? null : endpoint.endpoint(method);
    }

    private IndexedHttpEndpoint findHttp(String path) {
        IndexedHttpEndpoint exact = exactHttp.get(path);
        int exactOrder = exact == null ? Integer.MAX_VALUE : exact.order();
        for (IndexedHttpEndpoint pattern : patternHttp) {
            if (pattern.order() >= exactOrder) {
                break;
            }
            if (pattern.path().matches(path)) {
                return pattern;
            }
        }
        return exact;
    }

    private static Map<String, HttpEndpoint> methodEndpoints(HttpEndpointProperties endpoint) {
        if (endpoint.getMethods().isEmpty()) {
            return Map.of();
        }
        Map<String, HttpEndpoint> result = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, HttpMethodProperties> entry : endpoint.getMethods().entrySet()) {
            result.put(entry.getKey(), toEndpoint(merge(endpoint, entry.getValue())));
        }
        return result;
    }

    private static HttpEndpointProperties merge(HttpEndpointProperties endpoint, HttpMethodProperties methodProperties) {
        HttpEndpointProperties merged = new HttpEndpointProperties();
        merged.setRequest(methodProperties.getRequest() != null
                ? methodProperties.getRequest() : endpoint.getRequest());
        merged.setResponse(methodProperties.getResponse() != null
                ? methodProperties.getResponse() : endpoint.getResponse());
        merged.setExcludedFields(methodProperties.getExcludedFields() != null
                ? methodProperties.getExcludedFields() : endpoint.getExcludedFields());
        return merged;
    }

    private record IndexedHttpEndpoint(int order, HttpEndpoint defaultEndpoint, PathPattern path,
                                       Map<String, HttpEndpoint> methodEndpoints) {

        HttpEndpoint endpoint(String method) {
            return methodEndpoints.isEmpty() ? defaultEndpoint : methodEndpoints.getOrDefault(method, defaultEndpoint);
        }
    }
}
