package io.github.dimkich.integration.testing.web.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration of the web testing module, bound from {@code integration.testing.web.*}.
 * <p>
 * Global {@code host} and {@code ssl} values are defaults for every server. A server declared
 * under {@link #servers} inherits them unless it defines its own value.
 * {@code max-content-length} applies to every server and is not overridden per server. Client
 * settings are shared by all test HTTP clients of the context.
 * <p>
 * This class only carries the bound values. Validation, inheritance and the normalized view are
 * provided by {@link WebConfigurationNormalizer} and {@link WebConfiguration}.
 */
@Data
@ConfigurationProperties(prefix = "integration.testing.web", ignoreUnknownFields = false)
public class WebProperties {
    /**
     * Default maximum request body size of an embedded mock server.
     */
    public static final DataSize DEFAULT_MAX_CONTENT_LENGTH = DataSize.ofMegabytes(1);

    /**
     * Default host of an embedded mock server.
     */
    public static final String DEFAULT_HOST = "localhost";

    /**
     * Default TLS mode of an embedded mock server.
     */
    public static final boolean DEFAULT_SSL = false;

    /**
     * Default port of an embedded mock server; {@code 0} means an ephemeral port.
     */
    public static final int DEFAULT_PORT = 0;

    /**
     * Default host for every server; {@code localhost} when not configured.
     */
    private String host = DEFAULT_HOST;

    /**
     * Default TLS mode for every server; {@code false} when not configured.
     */
    private Boolean ssl = DEFAULT_SSL;

    /**
     * Maximum size of a request body accepted by every embedded mock server. A larger request is
     * rejected with {@code 413 Request Entity Too Large}.
     */
    private DataSize maxContentLength = DEFAULT_MAX_CONTENT_LENGTH;

    /**
     * Default fields excluded from comparison of web responses and mock requests. A server, an
     * endpoint and a method override add their own fields to these defaults.
     */
    @NestedConfigurationProperty
    private ExcludedFieldsProperties excludedFields = new ExcludedFieldsProperties();

    /**
     * Settings shared by all test HTTP clients.
     */
    private Client client = new Client();

    /**
     * Per-server settings, keyed by the server name. A server is declared by any property under
     * its name: port, SSL, host or an endpoint section.
     */
    private Map<String, WebServerProperties> servers = new LinkedHashMap<>();

    /**
     * Settings shared by all test HTTP clients.
     */
    @Data
    public static class Client {
        /**
         * Timeout of an ordinary HTTP request.
         */
        private Duration requestTimeout = Duration.ofSeconds(30);

        /**
         * Default timeout of an SSE subscription or a WebSocket handshake. A connection
         * declaration can override it with its own {@code connectTimeout}.
         */
        private Duration connectTimeout = Duration.ofSeconds(5);

        /**
         * Maximum wait for a WebSocket connection to become ready after the handshake. For Spring
         * WebSocket endpoints readiness means that the application has completed connection setup
         * and the frames written during it have been received. Endpoints without a readiness
         * signal wait up to the timeout (or until the connection closes) and then continue. The
         * timeout is not an error.
         */
        private Duration firstFrameTimeout = Duration.ofMillis(250);

        /**
         * Maximum wait for events and frames written by the system under test and for handling of
         * frames sent by the test client.
         */
        private Duration deliveryTimeout = Duration.ofSeconds(10);

        /**
         * Whether to wait until the application has handled every frame sent by the test client
         * through a connection whose readiness signal reports inbound handler instrumentation.
         * Native endpoints are not counted. Disable it when the handler delegates work to an
         * executor and the handler return is not a sufficient barrier.
         */
        private boolean awaitHandledFrames = true;
    }
}
