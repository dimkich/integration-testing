package io.github.dimkich.integration.testing.redis.config.container;

import com.playtika.testcontainer.common.properties.CommonContainerProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

/**
 * Settings of a Redis container started for one connection.
 * <p>
 * Common container settings (image, command, environment, startup timeout, reuse, pull policy,
 * labels, mounts and capabilities) are inherited from the Playtika
 * {@link CommonContainerProperties}. The connection starts a container by default, so this block
 * is optional: it only overrides the settings or disables the container with {@code enabled=false}
 * to use the external endpoint configured by the connection.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RedisContainerProperties extends CommonContainerProperties {

    /** Default Docker image. */
    public static final String DEFAULT_IMAGE = "redis:8.0.2-alpine";

    /** Default Redis port inside the container. */
    public static final int DEFAULT_PORT = 6379;

    /** Default readiness log regex of the official Redis image. */
    public static final String DEFAULT_WAIT_LOG_MESSAGE = ".*Ready to accept connections.*";

    /** Default number of log lines matching the readiness message. */
    public static final int DEFAULT_WAIT_LOG_TIMES = 1;

    /** Redis port inside the container; the default is used when not set. */
    private Integer port;

    /**
     * Password of the container; when set, the container starts with {@code --requirepass} and the
     * password is published to the connection. An empty value starts Redis without authentication.
     */
    private String password;

    /** Log readiness regex; overrides the default readiness check when set. */
    private String waitLogMessage;

    /** Number of log lines matching the readiness regex; 1 when not set. */
    private Integer waitLogTimes;

    @Override
    public String getDefaultDockerImage() {
        return DEFAULT_IMAGE;
    }

    /**
     * Returns the port inside the container: the configured value wins over the default.
     *
     * @return Redis port
     */
    public int resolvePort() {
        return port == null ? DEFAULT_PORT : port;
    }

    /**
     * Returns the published password: an empty string starts Redis without authentication.
     *
     * @return resolved password, never {@code null}
     */
    public String resolvePassword() {
        return StringUtils.hasText(password) ? password : "";
    }

    /**
     * Returns whether the container requires a password.
     *
     * @return {@code true} when a password is configured
     */
    public boolean hasPassword() {
        return StringUtils.hasText(password);
    }

    /**
     * Returns the readiness log regex: the configured value wins over the default.
     *
     * @return readiness regex
     */
    public String resolveWaitLogMessage() {
        return StringUtils.hasText(waitLogMessage) ? waitLogMessage : DEFAULT_WAIT_LOG_MESSAGE;
    }

    /**
     * Returns how many log lines must match the readiness regex.
     *
     * @return required match count
     */
    public int resolveWaitLogTimes() {
        return waitLogTimes == null ? DEFAULT_WAIT_LOG_TIMES : waitLogTimes;
    }
}
