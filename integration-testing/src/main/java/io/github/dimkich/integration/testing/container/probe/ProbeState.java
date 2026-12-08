package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import lombok.experimental.UtilityClass;
import org.testcontainers.containers.GenericContainer;

/**
 * Narrow bridge between the probe and the Spring integration points that live in other packages.
 * <p>
 * The probe state itself stays package-private. These methods are the only entry points for
 * packages that need to know whether the probe prepared the current test class and which
 * container was started for a connection.
 */
@UtilityClass
public class ProbeState {

    /**
     * Returns whether the current test class has a probe result.
     *
     * @return {@code true} when the probe prepared the current test class
     */
    public static boolean isProbed() {
        return ProbeContext.current() != null;
    }

    /**
     * Returns the container started by the probe for a connection.
     *
     * @param providerLabel  provider label
     * @param connectionName connection name
     * @return started container or {@code null}
     */
    public static GenericContainer<?> findContainer(String providerLabel, String connectionName) {
        ProbeResult result = ProbeContext.current();
        if (result == null) {
            return null;
        }
        ContainerHandle handle = result.findHandle(providerLabel, connectionName);
        return handle == null ? null : handle.getContainer();
    }
}
