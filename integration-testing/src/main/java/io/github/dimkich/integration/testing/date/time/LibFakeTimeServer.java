package io.github.dimkich.integration.testing.date.time;

import com.github.dockerjava.api.model.HostConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.testcontainers.containers.GenericContainer;

import java.io.IOException;

/**
 * Shared libfaketime server used by Docker containers with mocked time.
 * <p>
 * A container with {@code container.faketime: true} shares the IPC namespace of this server and
 * reads the timestamp file updated by {@link LibFakeTimeNowSetter}. The server is started on the
 * first instrumented container and stopped when the JUnit session closes. Containers reused
 * between test classes keep their IPC namespace and the timestamp file while the server is alive.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LibFakeTimeServer {

    private static final LibFakeTimeServer INSTANCE = new LibFakeTimeServer();
    private static final String DOCKER_IMAGE = "dimkich/libfaketime-server:0.2";
    private static final int PORT = 9999;

    private GenericContainer<?> container;

    /**
     * Returns the shared server instance.
     *
     * @return server instance
     */
    public static LibFakeTimeServer instance() {
        return INSTANCE;
    }

    /**
     * Starts the server if it is not running yet.
     *
     * @return Docker container id shared through the IPC namespace
     */
    public synchronized String ensureStarted() {
        if (container == null) {
            GenericContainer<?> startedContainer = createContainer();
            try {
                startedContainer.start();
                LibFakeTimeNowSetter.setUp(startedContainer.getHost(),
                        startedContainer.getMappedPort(PORT));
            } catch (Exception e) {
                stopQuietly(startedContainer, e);
                throw new IllegalStateException("Failed to start libfaketime-server", e);
            }
            container = startedContainer;
            log.info("Started libfaketime-server with image {}", DOCKER_IMAGE);
        }
        return container.getContainerId();
    }

    /**
     * Stops the server and closes the connection to its daemon.
     */
    public synchronized void stop() {
        try {
            LibFakeTimeNowSetter.tearDown();
        } catch (IOException e) {
            log.warn("Failed to close the connection to libfaketime-server", e);
        }
        if (container != null) {
            GenericContainer<?> stoppedContainer = container;
            container = null;
            try {
                stoppedContainer.stop();
                log.info("Stopped libfaketime-server");
            } catch (RuntimeException e) {
                log.warn("Failed to stop libfaketime-server", e);
            }
        }
    }

    @SuppressWarnings("resource")
    private static GenericContainer<?> createContainer() {
        return new GenericContainer<>(DOCKER_IMAGE)
                .withExposedPorts(PORT)
                .withCreateContainerCmdModifier(cmd -> {
                    HostConfig hostConfig = cmd.getHostConfig();
                    if (hostConfig == null) {
                        hostConfig = new HostConfig();
                        cmd.withHostConfig(hostConfig);
                    }
                    hostConfig.withIpcMode("shareable");
                });
    }

    private static void stopQuietly(GenericContainer<?> startedContainer, Exception failure) {
        try {
            startedContainer.stop();
        } catch (RuntimeException stopFailure) {
            failure.addSuppressed(stopFailure);
        }
    }
}
