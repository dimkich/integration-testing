package io.github.dimkich.integration.testing.container.lifecycle;

/**
 * A module component that must close its clients before the probe stops a container.
 * <p>
 * The session shutdown notifies every live application context before the containers stop. A
 * context that closes earlier notifies its own participants through its Spring listener, before
 * {@link ProbeReleaseListener} releases the container.
 * <p>
 * Implementations must be idempotent: the callback may run at the session end and later during
 * bean destruction.
 */
public interface ContainerShutdownParticipant {

    /**
     * Closes the network clients of the module.
     */
    void beforeContainerStop();
}
