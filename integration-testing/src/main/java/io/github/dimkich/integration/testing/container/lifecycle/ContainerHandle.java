package io.github.dimkich.integration.testing.container.lifecycle;

import io.github.dimkich.integration.testing.container.StartedContainer;
import lombok.AccessLevel;
import lombok.Getter;
import org.testcontainers.containers.GenericContainer;

import java.util.Map;

/**
 * A container started by the probe and the endpoint properties it publishes.
 * <p>
 * The handle is owned by the {@link ContainerRegistry}. A context that consumes the endpoints
 * acquires the handle; the container is stopped when the last context releases it. The registry
 * key includes the provider, the connection name and the fingerprint of the container
 * specification, so a container with a different specification is never reused.
 */
public final class ContainerHandle {

    @Getter(AccessLevel.PACKAGE)
    private final Key key;

    private final StartedContainer started;

    private final String endpointPrefix;

    private int uses;

    ContainerHandle(Key key, StartedContainer started, String endpointPrefix) {
        this.key = key;
        this.started = started;
        this.endpointPrefix = endpointPrefix;
    }

    public String getProviderLabel() {
        return key.providerLabel();
    }

    public String getConnectionName() {
        return key.connectionName();
    }

    public GenericContainer<?> getContainer() {
        return started.container();
    }

    /**
     * Returns endpoint properties with fully qualified property names.
     *
     * @return fully qualified endpoint properties
     */
    public Map<String, Object> getQualifiedEndpointProperties() {
        return started.qualified(endpointPrefix);
    }

    void acquire() {
        uses++;
    }

    void release() {
        if (uses > 0) {
            uses--;
        }
    }

    boolean isIdle() {
        return uses == 0;
    }

    /**
     * Identity of a started container.
     *
     * @param providerLabel  provider label
     * @param connectionName connection name
     * @param fingerprint    container specification fingerprint
     */
    record Key(String providerLabel, String connectionName, String fingerprint) {
    }
}
