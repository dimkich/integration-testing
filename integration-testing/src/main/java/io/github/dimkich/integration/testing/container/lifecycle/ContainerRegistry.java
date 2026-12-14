package io.github.dimkich.integration.testing.container.lifecycle;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.StartedContainer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Registry of containers started by the probe.
 * <p>
 * Containers are keyed by provider, connection name and the fingerprint of the container
 * specification. The same container is reused by every context that needs the same specification.
 * A context acquires the handles it consumes; the last released handle stops its container.
 * Containers started but never consumed are stopped after the test class. A container acquired by
 * an application context stays alive until the context is destroyed, so the context closes its
 * clients while the server is still available; the registrar releases the container after the
 * other beans. Containers that no context acquired are stopped when the JUnit session closes.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContainerRegistry {

    /** Upper bound of the threads that stop containers in parallel. */
    private static final int MAX_STOP_THREADS = 8;

    /** How long {@link #stop(List)} waits for the batch before giving up. */
    private static final int STOP_TIMEOUT_SECONDS = 30;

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
        List<ContainerHandle> idle = new ArrayList<>();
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
                idle.add(handle);
            }
        }
        stop(idle);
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
        stop(idle);
    }

    /**
     * Stops every container that is not acquired by any application context.
     * <p>
     * Used when the JUnit launcher session closes: Spring Test caches application contexts and
     * closes them later, at JVM shutdown. Containers acquired by such a context must stay alive
     * until the context destruction hook releases them; otherwise clients would be closed
     * against a stopped container.
     */
    public void stopIdle() {
        List<ContainerHandle> idle = new ArrayList<>();
        synchronized (this) {
            Iterator<Map.Entry<ContainerHandle.Key, ContainerHandle>> iterator = handles.entrySet().iterator();
            while (iterator.hasNext()) {
                ContainerHandle handle = iterator.next().getValue();
                if (handle.isIdle()) {
                    iterator.remove();
                    idle.add(handle);
                }
            }
        }
        stop(idle);
    }

    /**
     * Stops a batch of containers in parallel, so the shutdown time does not grow with the number
     * of containers.
     *
     * @param batch containers to stop
     */
    private void stop(List<ContainerHandle> batch) {
        if (batch.size() <= 1) {
            batch.forEach(this::stop);
            return;
        }
        int threads = Math.min(batch.size(), MAX_STOP_THREADS);
        ExecutorService executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "container-stop");
            thread.setDaemon(true);
            return thread;
        });
        try {
            for (ContainerHandle handle : batch) {
                executor.execute(() -> stop(handle));
            }
            executor.shutdown();
            if (!executor.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                log.warn("Container stop did not finish within {} seconds", STOP_TIMEOUT_SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while stopping containers");
        } finally {
            executor.shutdownNow();
        }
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
