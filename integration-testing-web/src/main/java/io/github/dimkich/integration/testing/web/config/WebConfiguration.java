package io.github.dimkich.integration.testing.web.config;

import org.springframework.util.unit.DataSize;

import java.util.Map;

/**
 * Normalized web configuration of the test context.
 * <p>
 * The value is built once from {@link WebProperties} after binding and before ordinary consumers
 * use it. Global server defaults are already merged and validated, and field exclusions are
 * inherited down to HTTP endpoints and their method overrides.
 * <p>
 * The normalized server objects are a snapshot owned by this configuration. Callers must treat
 * them and their nested collections as read-only.
 */
public final class WebConfiguration {
    private final WebClientSettings client;
    private final DataSize maxContentLength;
    private final ExcludedFieldsProperties excludedFields;
    private final Map<String, WebServerProperties> servers;

    WebConfiguration(WebClientSettings client, DataSize maxContentLength,
                     ExcludedFieldsProperties excludedFields, Map<String, WebServerProperties> servers) {
        this.client = client;
        this.maxContentLength = maxContentLength;
        this.excludedFields = excludedFields;
        this.servers = servers;
    }

    /**
     * Settings shared by all test HTTP clients.
     *
     * @return immutable client settings
     */
    public WebClientSettings client() {
        return client;
    }

    /**
     * Maximum size of a request body accepted by every embedded mock server.
     *
     * @return maximum request body size
     */
    public DataSize maxContentLength() {
        return maxContentLength;
    }

    /**
     * Fields excluded from comparison by default.
     *
     * @return global excluded fields
     */
    public ExcludedFieldsProperties excludedFields() {
        return excludedFields;
    }

    /**
     * Returns the normalized configuration of a server declared under
     * {@code integration.testing.web.servers}.
     *
     * @param name server name
     * @return normalized server configuration
     * @throws IllegalStateException when the server is not configured
     */
    public WebServerProperties server(String name) {
        WebServerProperties server = servers.get(name);
        if (server == null) {
            throw new IllegalStateException("Web server '" + name + "' is not configured. Known servers: "
                    + servers.keySet());
        }
        return server;
    }
}
