package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;

/**
 * Common view of an endpoint declared for any transport.
 * <p>
 * The contract exposes only what is common to HTTP, WebSocket and SSE endpoints. Transport-specific
 * settings, such as HTTP method overrides, stay in the concrete property class.
 */
public interface EndpointProperties {

    /**
     * Returns the endpoint path.
     *
     * @return endpoint path
     */
    String getPath();

    /**
     * Returns the serde configuration of incoming payloads.
     * <p>
     * SSE has no request payload, so its endpoint properties use this default.
     *
     * @return request serde configuration, or {@code null} when the transport has no request payload
     */
    @SuppressWarnings("SameReturnValue")
    default StandardSerdeProperties getRequest() {
        return null;
    }

    /**
     * Returns the serde configuration of outgoing payloads.
     *
     * @return response serde configuration
     */
    StandardSerdeProperties getResponse();
}
