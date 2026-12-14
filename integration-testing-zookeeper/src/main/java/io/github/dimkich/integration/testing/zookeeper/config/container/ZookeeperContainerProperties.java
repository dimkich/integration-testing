package io.github.dimkich.integration.testing.zookeeper.config.container;

import io.github.dimkich.integration.testing.container.ContainerProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

/**
 * Settings of a ZooKeeper container started for one connection.
 * <p>
 * Common container settings (image, command, environment, startup timeout, reuse, pull policy,
 * labels, mounts and capabilities) are inherited from {@link ContainerProperties}. The connection
 * starts a container by default, so this block is optional: it only overrides the settings or
 * disables the container with {@code enabled=false}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ZookeeperContainerProperties extends ContainerProperties {

    /** ZooKeeper client port inside the container; the default is used when not set. */
    private Integer port;

    /** Log readiness regex; overrides the default readiness check when set. */
    private String waitLogMessage;

    /** Number of log lines matching the readiness regex; 1 when not set. */
    private Integer waitLogTimes;

    @Override
    public String getDefaultDockerImage() {
        return "zookeeper:3.9.7";
    }

    /**
     * Returns whether the port is the default one.
     *
     * @return {@code true} when no explicit port is configured
     */
    public boolean isDefaultPort() {
        return port == null || port <= 0;
    }

    /**
     * Returns the client port inside the container: the configured value wins over the default.
     *
     * @return ZooKeeper client port
     */
    public int resolvePort() {
        return isDefaultPort() ? 2181 : port;
    }

    /**
     * Returns the readiness log regex: the configured value wins over the default.
     *
     * @return readiness regex
     */
    public String resolveWaitLogMessage() {
        return StringUtils.hasText(waitLogMessage) ? waitLogMessage : ".*binding to port.*";
    }

    /**
     * Returns how many log lines must match the readiness regex.
     *
     * @return required match count
     */
    public int resolveWaitLogTimes() {
        return waitLogTimes == null || waitLogTimes <= 0 ? 1 : waitLogTimes;
    }
}
