package io.github.dimkich.integration.testing.container;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.testcontainers.containers.GenericContainer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Started container and the properties its endpoint publishes.
 * <p>
 * Property keys are relative to {@code <connection-prefix>.<connection-name>.}; the container
 * handle adds the prefix and publishes the values into a property source with the highest
 * precedence. An empty map means there is nothing to publish.
 * <p>
 * The value also owns the failure cleanup: when anything fails after the start, the container is
 * stopped before the failure is rethrown.
 *
 * @param container  started container; ownership is transferred to the registrar
 * @param properties endpoint properties relative to the connection prefix
 */
public record StartedContainer(GenericContainer<?> container, Map<String, Object> properties) {

    public StartedContainer {
        Objects.requireNonNull(container, "container");
        properties = properties == null ? Map.of() : properties;
    }

    /**
     * Stops a container that failed after it had been started.
     *
     * @param container started container
     * @param failure   original failure
     */
    public static void stopOnFailure(GenericContainer<?> container, RuntimeException failure) {
        try {
            container.stop();
        } catch (RuntimeException stopFailure) {
            failure.addSuppressed(stopFailure);
        }
    }

    /**
     * Stops this container after a failure.
     *
     * @param failure original failure
     */
    public void stopOnFailure(RuntimeException failure) {
        stopOnFailure(container, failure);
    }

    /**
     * Returns endpoint properties with fully qualified property names.
     *
     * @param prefix connection property prefix
     * @return fully qualified endpoint properties
     */
    public Map<String, Object> qualified(String prefix) {
        if (properties.isEmpty()) {
            return Map.of();
        }
        String propertyPrefix = prefix.endsWith(".") ? prefix : prefix + ".";
        Map<String, Object> values = new LinkedHashMap<>();
        properties.forEach((key, value) -> values.put(propertyPrefix + key, value));
        return values;
    }

    /**
     * Publishes the endpoint properties under the given prefix with the highest precedence.
     * <p>
     * A trailing dot of the prefix is optional. When publication fails, the container is stopped
     * and the failure is rethrown.
     *
     * @param environment application environment
     * @param sourceName  property source name
     * @param prefix      connection property prefix
     */
    public void publish(ConfigurableEnvironment environment, String sourceName, String prefix) {
        if (properties.isEmpty()) {
            return;
        }
        try {
            environment.getPropertySources().addFirst(
                    new MapPropertySource(sourceName, qualified(prefix)));
        } catch (RuntimeException e) {
            stopOnFailure(e);
            throw e;
        }
    }
}
