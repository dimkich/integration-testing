package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerHandle;
import lombok.Getter;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Result of the pre-Spring probe for one test class.
 * <p>
 * The result contains the active providers, the specification of every declared connection and
 * every container that was started or reused. Endpoint properties are handed to the real
 * application environment before config data is resolved.
 */
@Getter
final class ProbeResult {

    private final Class<?> testClass;

    private final List<NamedContainerProvider<?>> providers;

    private final List<ConnectionSpec> connections;

    private final List<ContainerHandle> handles;

    private final List<String> skippedLocations;

    private ProbeResult(Class<?> testClass, List<NamedContainerProvider<?>> providers,
                        List<ConnectionSpec> connections, List<ContainerHandle> handles,
                        List<String> skippedLocations) {
        this.testClass = testClass;
        this.providers = List.copyOf(providers);
        this.connections = List.copyOf(connections);
        this.handles = List.copyOf(handles);
        this.skippedLocations = List.copyOf(skippedLocations);
    }

    static ProbeResult empty(Class<?> testClass) {
        return new ProbeResult(testClass, List.of(), List.of(), List.of(), List.of());
    }

    /**
     * Creates a builder of the probe result.
     *
     * @param testClass        test class
     * @param providers        active providers
     * @param skippedLocations remote locations skipped by the probe
     * @return result builder
     */
    static Builder builder(Class<?> testClass, List<NamedContainerProvider<?>> providers,
                           List<String> skippedLocations) {
        return new Builder(testClass, providers, skippedLocations);
    }

    boolean isEmpty() {
        return providers.isEmpty();
    }

    /**
     * Returns the specification of one connection.
     *
     * @param providerLabel provider label
     * @param connectionName connection name
     * @return specification or {@code null}
     */
    ConnectionSpec findSpec(String providerLabel, String connectionName) {
        for (ConnectionSpec spec : connections) {
            if (spec.matches(providerLabel, connectionName)) {
                return spec;
            }
        }
        return null;
    }

    /**
     * Returns the started container of one connection.
     *
     * @param providerLabel provider label
     * @param connectionName connection name
     * @return handle or {@code null}
     */
    ContainerHandle findHandle(String providerLabel, String connectionName) {
        for (ContainerHandle handle : handles) {
            if (handle.getProviderLabel().equals(providerLabel)
                    && handle.getConnectionName().equals(connectionName)) {
                return handle;
            }
        }
        return null;
    }

    /**
     * Publishes the endpoint properties of the result into an application environment.
     *
     * @param environment application environment
     */
    void publishEndpointsTo(ConfigurableEnvironment environment) {
        ProbeEndpoints endpoints = new ProbeEndpoints(environment);
        handles.forEach(endpoints::add);
        endpoints.publish();
    }

    /**
     * Container-relevant specification of one connection as seen by the probe.
     *
     * @param providerLabel human-readable provider name
     * @param connectionName connection name
     * @param containerized  whether the connection uses a container
     * @param specification  container specification resolved by the probe
     */
    record ConnectionSpec(String providerLabel, String connectionName, boolean containerized,
                          ConnectionSpecification specification) {

        /**
         * Returns whether the spec belongs to the given connection.
         *
         * @param providerLabel provider label
         * @param connectionName connection name
         * @return {@code true} when the spec belongs to the connection
         */
        boolean matches(String providerLabel, String connectionName) {
            return this.providerLabel.equals(providerLabel)
                    && this.connectionName.equals(connectionName);
        }

        /**
         * Returns whether the connection still has the same container specification.
         *
         * @param current current specification
         * @return {@code true} when the fingerprints are equal
         */
        boolean matches(ConnectionSpecification current) {
            return specification.matches(current);
        }
    }

    /**
     * Incremental builder of the probe result.
     */
    static final class Builder {

        private final Class<?> testClass;

        private final List<NamedContainerProvider<?>> providers;

        private final List<String> skippedLocations;

        private final List<ConnectionSpec> connections = new ArrayList<>();

        private final Set<ContainerHandle> handles = new LinkedHashSet<>();

        private Builder(Class<?> testClass, List<NamedContainerProvider<?>> providers,
                        List<String> skippedLocations) {
            this.testClass = testClass;
            this.providers = providers;
            this.skippedLocations = skippedLocations;
        }

        void addSpec(ConnectionSpec spec) {
            connections.add(spec);
        }

        void addHandle(ContainerHandle handle) {
            handles.add(handle);
        }

        ProbeResult build() {
            return new ProbeResult(testClass, providers, connections, List.copyOf(handles),
                    skippedLocations);
        }
    }
}
