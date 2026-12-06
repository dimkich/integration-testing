package io.github.dimkich.integration.testing.s3.config.container;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionBaseProperties;

import java.util.List;
import java.util.Map;

/**
 * Preset of an S3 container started for a connection.
 * <p>
 * A preset supplies defaults for the image, the S3 API port, environment, command, readiness
 * check and credential environment variables. Every value can be overridden by the common
 * container settings of the connection. {@link #GENERIC} has no defaults at all and requires an
 * explicit Docker image.
 * <p>
 * The defaults live in the enum constants, so adding a preset means adding one constant instead of
 * another branch in a factory. MinIO additionally builds its command from the configured data
 * directory and is the only preset that supports object notifications.
 */
public enum S3ContainerType {

    /** MinIO with the settings the module used before presets were introduced. */
    MINIO(S3ContainerProperties.DEFAULT_IMAGE, S3ConnectionBaseProperties.DEFAULT_PORT,
            Map.of("MINIO_BROWSER", "off", "MINIO_WORM", "off"), List.of(),
            "/minio/health/ready", null,
            "MINIO_ROOT_USER", "MINIO_ROOT_PASSWORD", "MINIO_SITE_REGION", true) {
        @Override
        public List<String> command(String directory) {
            return List.of("server", directory);
        }
    },

    /** LocalStack with the S3 service enabled. */
    LOCALSTACK("localstack/localstack:3.8.1", 4566,
            Map.of("SERVICES", "s3", "EAGER_SERVICE_LOADING", "1"), List.of(),
            null, ".*Ready\\.\\n",
            null, null, null, false),

    /** SeaweedFS started as an S3 gateway. */
    SEAWEEDFS("chrislusf/seaweedfs:4.56", 8333,
            Map.of(), List.of("server", "-s3", "-dir=/data"),
            null, ".*Start Seaweed S3 API Server.*",
            null, null, null, false),

    /** Adobe S3Mock, an in-memory S3 implementation for tests. */
    S3MOCK("adobe/s3mock:5.2.3", 9090,
            Map.of(), List.of(),
            "/", null,
            null, null, null, false),

    /** No preset: the image, port and readiness check must be configured explicitly. */
    GENERIC(null, S3ConnectionBaseProperties.DEFAULT_PORT,
            Map.of(), List.of(),
            null, null,
            null, null, null, false);

    private final String image;
    private final int port;
    private final Map<String, String> env;
    private final List<String> command;
    private final String waitHttpPath;
    private final String waitLogMessage;
    private final String accessKeyEnv;
    private final String secretKeyEnv;
    private final String regionEnv;
    private final boolean notifications;

    S3ContainerType(String image, int port, Map<String, String> env, List<String> command,
                    String waitHttpPath, String waitLogMessage, String accessKeyEnv,
                    String secretKeyEnv, String regionEnv, boolean notifications) {
        this.image = image;
        this.port = port;
        this.env = env;
        this.command = command;
        this.waitHttpPath = waitHttpPath;
        this.waitLogMessage = waitLogMessage;
        this.accessKeyEnv = accessKeyEnv;
        this.secretKeyEnv = secretKeyEnv;
        this.regionEnv = regionEnv;
        this.notifications = notifications;
    }

    /**
     * Returns the default Docker image of the preset.
     *
     * @return image name, or {@code null} for {@link #GENERIC}
     */
    String image() {
        return image;
    }

    /**
     * Returns the default S3 API port inside the container.
     *
     * @return API port
     */
    int port() {
        return port;
    }

    /**
     * Returns environment variables applied before the connection credentials.
     *
     * @return preset environment
     */
    Map<String, String> env() {
        return env;
    }

    /**
     * Returns the container command. MinIO builds the command from the configured data directory;
     * other presets return their fixed command.
     *
     * @param directory data directory of a MinIO container
     * @return container command, empty when the image default is used
     */
    List<String> command(String directory) {
        return command;
    }

    /**
     * Returns the HTTP readiness path of the preset.
     *
     * @return readiness path, may be {@code null}
     */
    String waitHttpPath() {
        return waitHttpPath;
    }

    /**
     * Returns the log readiness regex of the preset.
     *
     * @return readiness regex, may be {@code null}
     */
    String waitLogMessage() {
        return waitLogMessage;
    }

    /**
     * Returns the environment variable receiving the connection access key.
     *
     * @return variable name, may be {@code null}
     */
    String accessKeyEnv() {
        return accessKeyEnv;
    }

    /**
     * Returns the environment variable receiving the connection secret key.
     *
     * @return variable name, may be {@code null}
     */
    String secretKeyEnv() {
        return secretKeyEnv;
    }

    /**
     * Returns the environment variable receiving the connection region.
     *
     * @return variable name, may be {@code null}
     */
    String regionEnv() {
        return regionEnv;
    }

    /**
     * Returns whether the preset requires an explicit Docker image.
     *
     * @return {@code true} for {@link #GENERIC}
     */
    boolean requiresImage() {
        return null == image;
    }

    /**
     * Returns whether the S3 implementation supports object notifications. They are MinIO
     * specific and drive the best-effort body prefetch.
     *
     * @return {@code true} for {@link #MINIO}
     */
    public boolean supportsNotifications() {
        return notifications;
    }
}
