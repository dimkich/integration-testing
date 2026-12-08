package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Endpoint properties published by the probe into an application environment.
 * <p>
 * Endpoints are published incrementally while containers start, so a declaration that references
 * an endpoint of another container can be resolved. The same class performs the final handoff to
 * the real application environment.
 */
@RequiredArgsConstructor
final class ProbeEndpoints {

    /**
     * Name of the property source that contains the probe endpoints.
     */
    static final String SOURCE_NAME = "integrationTestingProbeEndpoints";

    private final ConfigurableEnvironment environment;

    private final Map<String, Object> values = new LinkedHashMap<>();

    /**
     * Adds the endpoint properties of a container.
     *
     * @param handle started container
     */
    void add(ContainerHandle handle) {
        values.putAll(handle.getQualifiedEndpointProperties());
    }

    /**
     * Publishes the accumulated endpoint properties with the highest precedence.
     */
    void publish() {
        environment.getPropertySources().remove(SOURCE_NAME);
        if (!values.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, values));
        }
    }
}
