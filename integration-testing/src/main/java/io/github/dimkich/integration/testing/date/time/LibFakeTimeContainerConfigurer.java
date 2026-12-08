package io.github.dimkich.integration.testing.date.time;

import com.github.dockerjava.api.command.CopyArchiveFromContainerCmd;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.command.InspectImageCmd;
import com.github.dockerjava.api.command.InspectImageResponse;
import com.github.dockerjava.api.command.RemoveContainerCmd;
import com.github.dockerjava.api.model.HostConfig;
import lombok.Cleanup;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;

import java.util.Locale;

/**
 * Configures a Docker container with libfaketime for deterministic time control.
 * <p>
 * The feature is enabled per container with {@code container.faketime: true}. For such a
 * container this class:
 * <ul>
 *   <li>connects the container to the shared {@link LibFakeTimeServer} IPC namespace;</li>
 *   <li>detects the container OS (linux vs alpine) and architecture (x64 vs arm64);</li>
 *   <li>mounts the matching libfaketime shared library from classpath resources;</li>
 *   <li>configures {@code LD_PRELOAD}, {@code FAKETIME_TIMESTAMP_FILE}, {@code TZ}, and related
 *   environment variables.</li>
 * </ul>
 * Supported resource paths: {@code libfaketime/linux_x64.so}, {@code linux_arm64.so},
 * {@code alpine_x64.so}, {@code alpine_arm64.so}.
 *
 * @see LibFakeTimeServer
 * @see LibFakeTimeNowSetter
 */
@Slf4j
@UtilityClass
public class LibFakeTimeContainerConfigurer {
    private static final String FAKETIME_RC = "/dev/shm/faketime.rc";
    private static final String CONTAINER_LIB_PATH = "/tmp/libfaketime.so";
    @SuppressWarnings("OctalInteger")
    private static final int EXEC_PERMISSIONS = 0755;

    /**
     * Applies libfaketime to the given container.
     *
     * @param container not started Testcontainers container
     * @throws IllegalStateException if no matching libfaketime binary is found in classpath
     */
    public static void applyTo(GenericContainer<?> container) {
        String imageName = container.getDockerImageName();
        InspectImageResponse inspect;
        @Cleanup InspectImageCmd imgCmd = container.getDockerClient()
                .inspectImageCmd(imageName);
        inspect = imgCmd.exec();

        String arch = inspect.getArch();
        String imageArch = arch != null ? arch.toLowerCase(Locale.ROOT) : "";
        String osArch = imageArch.contains("arm") || imageArch.contains("aarch") ? "arm64" : "x64";

        String type = detectOsType(container);

        String resource = "libfaketime/" + type + "_" + osArch + ".so";

        if (LibFakeTimeContainerConfigurer.class.getClassLoader().getResource(resource) == null) {
            log.error("FAILED to find libfaketime binary for container {}. Expected path: {}", imageName, resource);
            log.error("Supported combinations: linux_x64, linux_arm64, alpine_x64, alpine_arm64");
            throw new IllegalStateException("Missing libfaketime binary: " + resource);
        }

        String serverContainerId = LibFakeTimeServer.instance().ensureStarted();
        try {
            container.withCreateContainerCmdModifier(cmd -> {
                HostConfig hostConfig = cmd.getHostConfig();
                if (hostConfig == null) {
                    hostConfig = new HostConfig();
                    cmd.withHostConfig(hostConfig);
                }
                hostConfig.withIpcMode("container:" + serverContainerId);
            });
            container.withCopyFileToContainer(
                    MountableFile.forClasspathResource(resource, EXEC_PERMISSIONS),
                    CONTAINER_LIB_PATH
            );
            container.withEnv("LD_PRELOAD", CONTAINER_LIB_PATH);
            container.withEnv("FAKETIME_TIMESTAMP_FILE", FAKETIME_RC);
            container.withEnv("TZ", "UTC");
            container.withEnv("FAKETIME_NO_CACHE", "1");
            container.withEnv("DONT_FAKE_MONOTONIC", "1");
            log.debug("Applying libfaketime to container: {} (OS: {}, Arch: {})", imageName, type, osArch);
        } catch (RuntimeException e) {
            log.error("Failed to configure libfaketime for container {}", imageName, e);
            throw e;
        }
    }

    /**
     * Detects the OS type (linux or alpine) for choosing the correct libfaketime binary.
     */
    private static String detectOsType(GenericContainer<?> container) {
        String imageName = container.getDockerImageName().toLowerCase(Locale.ROOT);
        if (imageName.contains("alpine") || imageName.contains("musl")) {
            return "alpine";
        }
        if (imageName.contains("debian") || imageName.contains("ubuntu") || imageName.contains("centos")) {
            return "linux";
        }
        return detectByFileSystem(container);
    }

    /**
     * Fallback detection of alpine vs glibc linux by probing for musl loader in the image.
     */
    private static String detectByFileSystem(GenericContainer<?> container) {
        String imageName = container.getDockerImageName();
        String tempId;
        try {
            @Cleanup CreateContainerCmd createCmd = container.getDockerClient().createContainerCmd(imageName);
            tempId = createCmd.exec().getId();
        } catch (Exception e) {
            return "linux";
        }
        try {
            if (hasMuslLoader(container, tempId, "/lib/ld-musl-x86_64.so.1")
                    || hasMuslLoader(container, tempId, "/lib/ld-musl-aarch64.so.1")) {
                return "alpine";
            }
            return "linux";
        } finally {
            removeContainer(container, tempId);
        }
    }

    private static boolean hasMuslLoader(GenericContainer<?> container, String containerId, String path) {
        try {
            @Cleanup CopyArchiveFromContainerCmd copyCmd =
                    container.getDockerClient().copyArchiveFromContainerCmd(containerId, path);
            copyCmd.exec().close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void removeContainer(GenericContainer<?> container, String containerId) {
        try {
            @Cleanup RemoveContainerCmd rmCmd = container.getDockerClient().removeContainerCmd(containerId);
            rmCmd.withForce(true).exec();
        } catch (RuntimeException ignored) {
            // The temporary probe container is removed on a best-effort basis.
        }
    }
}
