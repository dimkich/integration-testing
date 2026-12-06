package io.github.dimkich.integration.testing.s3.config.container;

import com.playtika.testcontainer.common.properties.CommonContainerProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * Settings of an S3 container started for one {@link S3ConnectionProperties}.
 * <p>
 * Common container settings (image, command, environment, startup timeout, reuse, pull policy,
 * labels, mounts and capabilities) are inherited from the Playtika
 * {@link CommonContainerProperties}. The {@link #type} selects a preset with defaults for a known
 * S3 implementation; every common setting and the preset-specific wait and credential settings
 * override those defaults. {@link S3ContainerType#GENERIC} has no defaults and requires an explicit
 * {@code docker-image}.
 * <p>
 * The connection starts a container by default, so this block is optional: it only overrides the
 * settings or disables the container with {@code enabled=false} to use the external endpoint
 * configured by the connection.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class S3ContainerProperties extends CommonContainerProperties {

    /** Default Docker image used by the MinIO preset. */
    public static final String DEFAULT_IMAGE = "bitnamilegacy/minio:latest";

    /** Default MinIO data directory inside the container. */
    public static final String DEFAULT_DIRECTORY = "/tmp/minio-data";

    /** Default HTTP status of the readiness check. */
    public static final int DEFAULT_WAIT_HTTP_STATUS = 200;

    /** Default number of log lines matching the readiness message. */
    public static final int DEFAULT_WAIT_LOG_TIMES = 1;

    /** Container preset; {@link S3ContainerType#MINIO} when not set. */
    private S3ContainerType type = S3ContainerType.MINIO;

    /** S3 API port inside the container; the preset default is used when not set. */
    private Integer port;

    /** MinIO data directory inside the container. */
    private String directory = DEFAULT_DIRECTORY;

    /** HTTP readiness path; overrides the preset readiness check when set. */
    private String waitHttpPath;

    /** HTTP readiness status; 200 when not set. */
    private Integer waitHttpStatus;

    /** Log readiness regex; overrides the preset readiness check when set. */
    private String waitLogMessage;

    /** Number of log lines matching the readiness regex; 1 when not set. */
    private Integer waitLogTimes;

    /** Environment variable receiving the connection access key; overrides the preset when set. */
    private String accessKeyEnv;

    /** Environment variable receiving the connection secret key; overrides the preset when set. */
    private String secretKeyEnv;

    /** Environment variable receiving the connection region; overrides the preset when set. */
    private String regionEnv;

    @Override
    public String getDefaultDockerImage() {
        return resolveType().image();
    }

    /**
     * Returns the preset with the MinIO default when the type is not configured.
     *
     * @return resolved container type
     */
    public S3ContainerType resolveType() {
        return type == null ? S3ContainerType.MINIO : type;
    }

    /**
     * Returns the S3 API port: the configured value wins over the preset default.
     *
     * @return resolved API port
     */
    public int resolvePort() {
        if (port != null) {
            return port;
        }
        return resolveType().port();
    }

    /**
     * Returns the data directory inside a MinIO container: a blank configured value falls back to
     * {@link #DEFAULT_DIRECTORY}.
     *
     * @return resolved data directory
     */
    public String resolveDirectory() {
        return StringUtils.hasText(directory) ? directory : DEFAULT_DIRECTORY;
    }

    /**
     * Returns environment variables of the preset. The connection credentials are applied by the
     * provider afterward and the common {@code env} settings override both.
     *
     * @return preset environment, never {@code null}
     */
    public Map<String, String> resolvePresetEnv() {
        return resolveType().env();
    }

    /**
     * Returns the container command: the MinIO preset builds it from {@link #resolveDirectory()},
     * other presets return their configured command. The common {@code command} setting overrides
     * the result.
     *
     * @return container command, empty when the image default is used
     */
    public List<String> resolveCommand() {
        return resolveType().command(resolveDirectory());
    }

    /**
     * Returns the HTTP readiness path: an explicitly configured wait check wins over the preset.
     *
     * @return readiness path, may be {@code null}
     */
    public String resolveWaitHttpPath() {
        return hasExplicitWait() ? waitHttpPath : resolveType().waitHttpPath();
    }

    /**
     * Returns the log readiness regex: an explicitly configured wait check wins over the preset.
     *
     * @return readiness regex, may be {@code null}
     */
    public String resolveWaitLogMessage() {
        return hasExplicitWait() ? waitLogMessage : resolveType().waitLogMessage();
    }

    /**
     * Returns the HTTP status expected by the readiness check.
     *
     * @return expected status
     */
    public int resolveWaitHttpStatus() {
        return waitHttpStatus == null ? DEFAULT_WAIT_HTTP_STATUS : waitHttpStatus;
    }

    /**
     * Returns how many log lines must match the readiness regex.
     *
     * @return required match count
     */
    public int resolveWaitLogTimes() {
        return waitLogTimes == null ? DEFAULT_WAIT_LOG_TIMES : waitLogTimes;
    }

    /**
     * Returns the environment variable of the access key: the configured name wins over the preset.
     *
     * @return environment variable name, may be {@code null}
     */
    public String resolveAccessKeyEnv() {
        return StringUtils.hasText(accessKeyEnv)
                ? accessKeyEnv : resolveType().accessKeyEnv();
    }

    /**
     * Returns the environment variable of the secret key: the configured name wins over the preset.
     *
     * @return environment variable name, may be {@code null}
     */
    public String resolveSecretKeyEnv() {
        return StringUtils.hasText(secretKeyEnv)
                ? secretKeyEnv : resolveType().secretKeyEnv();
    }

    /**
     * Returns the environment variable of the region: the configured name wins over the preset.
     *
     * @return environment variable name, may be {@code null}
     */
    public String resolveRegionEnv() {
        return StringUtils.hasText(regionEnv)
                ? regionEnv : resolveType().regionEnv();
    }

    /**
     * Returns whether the connection configured its own wait check instead of the preset one.
     *
     * @return {@code true} when an HTTP path or a log message is configured
     */
    public boolean hasExplicitWait() {
        return StringUtils.hasText(waitHttpPath) || StringUtils.hasText(waitLogMessage);
    }
}
