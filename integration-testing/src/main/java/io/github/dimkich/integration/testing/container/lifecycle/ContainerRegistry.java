package io.github.dimkich.integration.testing.container.lifecycle;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.StartedContainer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Registry of containers started by the probe.
 * <p>
 * Containers are keyed by provider, connection name and the fingerprint of the container
 * specification. The same container is reused by every context that needs the same specification.
 * A context acquires the handles it consumes; the last released handle stops its container.
 * Containers started but never consumed are stopped after the test class. Everything left is
 * stopped when the JUnit session closes; before that, the probe notifies the live application
 * contexts so their clients are closed before the server disappears.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContainerRegistry {

    private static final ContainerRegistry INSTANCE = new ContainerRegistry();

    private final Map<ContainerHandle.Key, ContainerHandle> handles = new LinkedHashMap<>();

    private final Map<ConfigurableEnvironment, List<ContainerHandle>> sessions = new WeakHashMap<>();

    public static ContainerRegistry instance() {
        return INSTANCE;
    }

    /**
     * Returns an existing handle for the connection.
     * <p>
     * The lookup is separate from the start, so a container can be started outside the registry
     * lock and several containers of one probe can start in parallel.
     *
     * @param provider    container provider
     * @param name        connection name
     * @param fingerprint container specification fingerprint
     * @return existing handle or {@code null}
     */
    public synchronized ContainerHandle find(NamedContainerProvider<?> provider, String name,
                                             String fingerprint) {
        ContainerHandle handle = handles.get(
                new ContainerHandle.Key(provider.getLabel(), name, fingerprint));
        if (handle != null) {
            log.debug("Reusing {} container for connection '{}'", provider.getLabel(), name);
        }
        return handle;
    }

    /**
     * Registers a started container.
     * <p>
     * A concurrent probe may have started the same container in the meantime. The duplicate is
     * stopped and the existing handle is returned, so every caller shares one container.
     *
     * @param provider    container provider
     * @param name        connection name
     * @param fingerprint container specification fingerprint
     * @param started     started container
     * @return registered handle and whether it was created by this call
     */
    public StartedHandle register(NamedContainerProvider<?> provider, String name,
                                  String fingerprint, StartedContainer started) {
        ContainerHandle.Key key = new ContainerHandle.Key(provider.getLabel(), name, fingerprint);
        ContainerHandle existing;
        synchronized (this) {
            existing = handles.get(key);
            if (null == existing) {
                ContainerHandle handle = new ContainerHandle(key, started,
                        provider.getPrefix() + "." + name);
                handles.put(key, handle);
                return new StartedHandle(handle, true);
            }
        }
        log.warn("{} container for connection '{}' was started twice; stopping the duplicate",
                provider.getLabel(), name);
        stopDuplicate(started, provider.getLabel(), name);
        return new StartedHandle(existing, false);
    }

    @SuppressWarnings("resource")
    private static void stopDuplicate(StartedContainer started, String providerLabel, String name) {
        GenericContainer<?> container = started.container();
        try {
            container.stop();
        } catch (RuntimeException e) {
            log.warn("Failed to stop duplicate {} container for connection '{}'",
                    providerLabel, name, e);
        }
    }

    /**
     * Container handle and whether this call started the container.
     *
     * @param handle  container handle
     * @param created {@code true} when the container was started by this call
     */
    public record StartedHandle(ContainerHandle handle, boolean created) {
    }

    /**
     * Marks the handles as used by the environment.
     * <p>
     * The call is idempotent for the same environment: an environment is post-processed once.
     *
     * @param environment  application environment
     * @param probeHandles probe handles
     */
    public synchronized void acquire(ConfigurableEnvironment environment,
                                     List<ContainerHandle> probeHandles) {
        if (sessions.containsKey(environment) || probeHandles.isEmpty()) {
            return;
        }
        List<ContainerHandle> acquired = new ArrayList<>(probeHandles.size());
        for (ContainerHandle handle : probeHandles) {
            handle.acquire();
            acquired.add(handle);
        }
        sessions.put(environment, acquired);
        log.debug("Acquired {} container(s) for the application environment", acquired.size());
    }

    /**
     * Releases the containers used by the environment. Stops the containers whose last user is
     * released.
     *
     * @param environment application environment
     */
    public void release(ConfigurableEnvironment environment) {
        List<ContainerHandle> released;
        synchronized (this) {
            released = sessions.remove(environment);
        }
        if (released != null) {
            releaseHandles(released);
        }
    }

    private void releaseHandles(List<ContainerHandle> released) {
        for (ContainerHandle handle : released) {
            boolean stop;
            synchronized (this) {
                handle.release();
                stop = handle.isIdle();
                if (stop) {
                    handles.remove(handle.getKey());
                }
            }
            if (stop) {
                stop(handle);
            }
        }
    }

    /**
     * Stops containers started by the probe that no environment acquired.
     *
     * @param probeHandles probe handles
     */
    public void stopIdle(List<ContainerHandle> probeHandles) {
        List<ContainerHandle> idle = new ArrayList<>();
        synchronized (this) {
            for (ContainerHandle handle : probeHandles) {
                if (handle.isIdle() && handles.remove(handle.getKey()) != null) {
                    idle.add(handle);
                }
            }
        }
        idle.forEach(this::stop);
    }

    /**
     * Stops every container left in the registry.
     * <p>
     * {@link ContainerContexts#beforeContainerStop()} must be called before this method, so the
     * clients of the live application contexts are already closed when the server disappears.
     */
    public void stopAll() {
        List<ContainerHandle> remaining;
        synchronized (this) {
            remaining = new ArrayList<>(handles.values());
            handles.clear();
            sessions.clear();
        }
        remaining.forEach(this::stop);
    }

    private void stop(ContainerHandle handle) {
        GenericContainer<?> container = handle.getContainer();
        try {
            log.info("Stopping {} container for connection '{}'",
                    handle.getProviderLabel(), handle.getConnectionName());
            container.stop();
        } catch (RuntimeException e) {
            log.warn("Failed to stop {} container for connection '{}'",
                    handle.getProviderLabel(), handle.getConnectionName(), e);
        }
    }
}
