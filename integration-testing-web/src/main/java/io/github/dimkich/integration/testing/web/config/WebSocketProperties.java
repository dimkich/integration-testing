package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;

/**
 * Serde configuration of a WebSocket endpoint. {@code request} describes frames received from the
 * system under test, {@code response} describes messages written to the socket.
 */
@Data
public class WebSocketProperties implements EndpointProperties {
    private String path;
    private StandardSerdeProperties request;
    private StandardSerdeProperties response;
}
