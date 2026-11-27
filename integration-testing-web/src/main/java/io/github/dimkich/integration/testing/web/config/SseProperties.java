package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;

/**
 * Serde configuration of an SSE endpoint. {@code response} describes events written to the stream.
 */
@Data
public class SseProperties implements EndpointProperties {
    private String path;
    private StandardSerdeProperties response;
}
