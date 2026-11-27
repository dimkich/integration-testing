package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

/**
 * Validates the bound web configuration and applies inheritance before the context is refreshed.
 * <p>
 * Global {@code host} and {@code ssl} values are merged into every server. Field exclusions are
 * inherited from the web level to a server, then to its HTTP endpoints and method overrides. The
 * normalized snapshot is exposed by {@link WebConfiguration}; the source DTOs are not used by
 * runtime consumers.
 */
@RequiredArgsConstructor
public final class WebConfigurationNormalizer {
    private final WebProperties properties;
    private final PropertyInheritanceMerger merger;

    /**
     * Validates the configuration and builds its normalized snapshot.
     *
     * @return normalized configuration
     * @throws IllegalStateException when the configuration is inconsistent
     */
    public WebConfiguration normalize() {
        validateMaxContentLength();
        Map<String, WebServerProperties> servers = new LinkedHashMap<>();
        properties.getServers().forEach((name, server) -> {
            merger.merge(server, properties);
            validateServer(name, server);
            inheritFields(server);
            servers.put(name, server);
        });
        return new WebConfiguration(clientSettings(properties.getClient()), properties.getMaxContentLength(),
                properties.getExcludedFields(), servers);
    }

    private static WebClientSettings clientSettings(WebProperties.Client client) {
        return new WebClientSettings(client.getRequestTimeout(), client.getConnectTimeout(),
                client.getFirstFrameTimeout(), client.getDeliveryTimeout(), client.isAwaitHandledFrames());
    }

    /**
     * Fails at startup when the configured request body limit cannot be applied by the servers.
     */
    private void validateMaxContentLength() {
        DataSize maxContentLength = properties.getMaxContentLength();
        if (maxContentLength == null || maxContentLength.toBytes() <= 0) {
            throw new IllegalStateException("integration.testing.web.max-content-length must be positive");
        }
        if (maxContentLength.toBytes() > Integer.MAX_VALUE) {
            throw new IllegalStateException("integration.testing.web.max-content-length must not exceed 2 GB");
        }
    }

    private void validateServer(String serverName, WebServerProperties server) {
        validateEndpoints(serverName, "http", "HTTP", server.getHttp(), (endpoint, location) -> {
            validateEndpoint(endpoint, location);
            validateMethods(endpoint, location);
        });
        validateEndpoints(serverName, "websockets", "WebSocket", server.getWebsockets(),
                this::validateEndpoint);
        validateEndpoints(serverName, "sse", "SSE", server.getSse(), this::validateEndpoint);
    }

    private void validateEndpoint(EndpointProperties endpoint, String location) {
        validateSerde(endpoint.getRequest(), location + ".request");
        validateSerde(endpoint.getResponse(), location + ".response");
    }

    private <T extends EndpointProperties> void validateEndpoints(String serverName, String section, String label,
                                                                  List<T> endpoints,
                                                                  BiConsumer<T, String> validate) {
        Set<String> paths = new HashSet<>();
        for (int i = 0; i < endpoints.size(); i++) {
            T endpoint = endpoints.get(i);
            String location = "servers[" + serverName + "]." + section + "[" + i + "]";
            String path = endpoint == null ? null : endpoint.getPath();
            if (path == null) {
                throw new IllegalStateException(label + " endpoint path is not configured at " + location);
            }
            if (!paths.add(path)) {
                throw new IllegalStateException("Duplicate " + label + " endpoint path ['" + path
                        + "'] at " + location);
            }
            validate.accept(endpoint, location);
        }
    }

    private void validateMethods(HttpEndpointProperties endpoint, String path) {
        if (endpoint.getMethods() == null || endpoint.getMethods().isEmpty()) {
            return;
        }
        Set<String> methods = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, HttpMethodProperties> entry : endpoint.getMethods().entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                throw new IllegalStateException("HTTP method override is empty at " + path + ".methods");
            }
            if (!methods.add(entry.getKey())) {
                throw new IllegalStateException("Duplicate HTTP method override ['" + entry.getKey()
                        + "'] at " + path + ".methods");
            }
            String methodPath = path + ".methods[" + entry.getKey() + "]";
            validateSerde(entry.getValue().getRequest(), methodPath + ".request");
            validateSerde(entry.getValue().getResponse(), methodPath + ".response");
        }
    }

    /**
     * Applies field exclusions from the server level to its HTTP endpoints and from an endpoint to
     * its method overrides. Sets are merged by the merger, so a narrower level only adds fields.
     */
    private void inheritFields(WebServerProperties server) {
        server.getHttp().forEach(endpoint -> {
            merger.merge(endpoint, server);
            endpoint.getMethods().values().forEach(method -> merger.merge(method, endpoint));
        });
    }

    private static void validateSerde(StandardSerdeProperties properties, String path) {
        if (properties == null) {
            return;
        }
        try {
            SerdeRoleCollector collector = new SerdeRoleCollector();
            properties.reportRoles(collector);
            collector.validate();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Invalid serde config at " + path + ": " + e.getMessage(), e);
        }
    }
}
