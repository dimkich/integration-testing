package io.github.dimkich.integration.testing.container;

import com.github.dockerjava.api.model.Capability;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.With;
import org.testcontainers.containers.BindMode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Common settings of a container started for one connection.
 * <p>
 * Every module extends this class with its own image defaults, ports and readiness checks. The
 * settings are bound from the {@code container} block of the connection, for example
 * {@code integration.testing.redis.connections.redisTemplate.container}.
 * <p>
 * A module starts a container by default, so the block is optional: it only overrides the
 * defaults or disables the container with {@code enabled=false} to use an external endpoint.
 */
@Data
public abstract class ContainerProperties {

    /**
     * Custom Docker image. When not set, {@link #getDefaultDockerImage()} is used.
     */
    private String dockerImage;

    /**
     * Overrides only the tag of the Docker image.
     */
    private String dockerImageVersion;

    /**
     * Maximum time in seconds until the container should have started.
     */
    private long waitTimeoutInSeconds = 60;

    /**
     * Enables the container. When {@code false}, the connection uses an external endpoint.
     */
    private boolean enabled = true;

    /**
     * Reuses a container between test runs.
     */
    private boolean reuseContainer = false;

    /**
     * Pulls the Docker image before every start.
     */
    private boolean usePullAlwaysPolicy = false;

    /**
     * Container startup command.
     */
    private String[] command;

    /**
     * Attaches the container log to the test log.
     */
    private boolean attachContainerLog = false;

    /**
     * Applies libfaketime to the container so its system clock follows the time mocked by
     * {@code @MockJavaTime}. Disabled by default: the container receives a native library, shares
     * the IPC namespace with a helper container and cannot be reused between test runs.
     */
    private boolean faketime = false;

    /**
     * Environment variables of the container.
     */
    private Map<String, String> env = new HashMap<>();

    /**
     * Labels added to the container.
     */
    private Map<String, String> label = new HashMap<>();

    /**
     * Files and directories copied into the container from the classpath.
     */
    private List<CopyFileProperties> filesToInclude = new ArrayList<>();

    /**
     * Host files and directories mounted into the container.
     */
    private List<MountVolume> mountVolumes = new ArrayList<>();

    /**
     * Capabilities enabled for the container.
     */
    private List<Capability> capabilities = new ArrayList<>();

    /**
     * Tmpfs mounts of the container.
     */
    private TmpFs tmpFs = new TmpFs();

    /**
     * Returns the startup timeout of the container.
     *
     * @return startup timeout
     */
    public Duration getTimeoutDuration() {
        return Duration.ofSeconds(waitTimeoutInSeconds);
    }

    /**
     * Returns the module's default Docker image.
     *
     * @return Docker image name, or {@code null} when the module requires an explicit image
     */
    public abstract String getDefaultDockerImage();

    /**
     * A classpath file or directory copied into the container.
     */
    @Data
    @With
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CopyFileProperties {

        /**
         * Classpath resource to copy.
         */
        private String classpathResource;

        /**
         * Destination path inside the container.
         */
        private String containerPath;
    }

    /**
     * A host file or directory mounted into the container.
     */
    @Data
    @With
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MountVolume {

        /**
         * Host path to mount.
         */
        private String hostPath;

        /**
         * Destination path inside the container.
         */
        private String containerPath;

        /**
         * Mount access mode.
         */
        private BindMode mode = BindMode.READ_ONLY;
    }

    /**
     * Tmpfs mounts of the container.
     */
    @Data
    public static class TmpFs {

        /**
         * Container directories replaced by tmpfs mounts.
         */
        private List<TmpFsMount> mounts = new ArrayList<>();

        /**
         * One tmpfs mount.
         */
        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        public static class TmpFsMount {

            /**
             * Container directory replaced by tmpfs.
             */
            private String folder;

            /**
             * Tmpfs mount options.
             */
            private String options = "";
        }
    }
}
