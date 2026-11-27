package io.github.dimkich.integration.testing.web.config;

import lombok.Data;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration of a single embedded server.
 * <p>
 * {@code host} and {@code ssl} are nullable so that unspecified values are inherited from
 * {@link WebProperties}. Endpoints are lists: Spring Boot normalizes map keys containing
 * {@code /} and loses the path, so the path is an explicit field of every endpoint entry.
 * <p>
 * This class only carries the bound values. Validation and inheritance are applied by
 * {@link WebConfigurationNormalizer}.
 */
@Data
public class WebServerProperties {
    /**
     * Host the server is bound to; inherits {@link WebProperties#getHost()} when not set.
     */
    private String host;

    /**
     * Listening port; {@code 0} means an ephemeral port chosen by the operating system.
     */
    private int port;

    /**
     * URL of the started server. The value is published into the environment as
     * {@code integration.testing.web.servers.<name>.url} and bound back into this field, so the
     * property is accepted by strict binding. The module reads actual URLs from the server
     * manager; this field is a read-only view for test code.
     */
    private String url;

    /**
     * Whether the server uses TLS; inherits {@link WebProperties#getSsl()} when not set.
     */
    private Boolean ssl;

    private List<HttpEndpointProperties> http = new ArrayList<>();

    private List<WebSocketProperties> websockets = new ArrayList<>();

    private List<SseProperties> sse = new ArrayList<>();

    /**
     * Fields excluded from comparison, inherited by every HTTP endpoint of this server.
     */
    @NestedConfigurationProperty
    private ExcludedFieldsProperties excludedFields;
}
