package io.github.dimkich.integration.testing.kafka.config.container;

import com.playtika.testcontainer.common.properties.CommonContainerProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * Settings of a Kafka container started for one connection.
 * <p>
 * Common container settings (image, command, environment, startup timeout, reuse, pull policy,
 * labels, mounts and capabilities) are inherited from the Playtika
 * {@link CommonContainerProperties}. The {@link #mode} selects the Kafka architecture and the
 * startup preset. When the mode is not set, it is detected from the Docker image: an
 * {@code apache/kafka} image and a {@code confluentinc/cp-kafka} 8.x image start a KRaft broker,
 * a {@code confluentinc/cp-kafka} 7.x image starts an embedded ZooKeeper and the legacy ZooKeeper
 * broker. An image that does not identify the architecture requires an explicit mode.
 * <p>
 * {@link KafkaContainerMode#CUSTOM} is never detected: it must be set explicitly and means the
 * user supplies the startup settings. The remaining Kafka-specific settings override readiness,
 * ports and the KRaft cluster id when the mode defaults do not fit.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class KafkaContainerProperties extends CommonContainerProperties {

    /** Default Docker image: the previous embedded Kafka image with an embedded ZooKeeper. */
    public static final String DEFAULT_IMAGE = "confluentinc/cp-kafka:7.5.2";

    /** Default broker port inside the container. */
    public static final int DEFAULT_PORT = 9092;

    /** Default embedded ZooKeeper port inside the container. */
    public static final int DEFAULT_ZOOKEEPER_PORT = 2181;

    /** Default KRaft cluster id. It is stable so a reused container keeps its metadata. */
    public static final String DEFAULT_CLUSTER_ID = "4L6g3nShT-eMCtK--X86sw";

    /** Default number of log lines matching the readiness message. */
    public static final int DEFAULT_WAIT_LOG_TIMES = 1;

    /**
     * Startup mode; detected from the Docker image when not set. {@link KafkaContainerMode#CUSTOM}
     * is never detected and must be selected explicitly.
     */
    private KafkaContainerMode mode;

    /** Broker port inside the container; the preset default is used when not set. */
    private Integer port;

    /** Embedded ZooKeeper port inside the container; used only by the ZooKeeper image. */
    private Integer zookeeperPort;

    /** KRaft cluster id; used only by the KRaft image. */
    private String clusterId = DEFAULT_CLUSTER_ID;

    /** Log readiness regex; overrides the mode preset when set. */
    private String waitLogMessage;

    /** Number of log lines matching the readiness regex; 1 when not set. */
    private Integer waitLogTimes;

    /** Broker startup script; overrides the mode preset when set. */
    private String startScript;

    @Override
    public String getDefaultDockerImage() {
        return DEFAULT_IMAGE;
    }

    /**
     * Returns the selected startup mode: the configured value or the mode detected from the image.
     *
     * @return startup mode, never {@code null}
     */
    KafkaContainerMode resolveMode() {
        return mode == null ? KafkaContainerMode.detect(resolveImage()) : mode;
    }

    /**
     * Returns the configured or default Docker image.
     *
     * @return image name
     */
    public String resolveImage() {
        String image = StringUtils.hasText(getDockerImage()) ? getDockerImage() : DEFAULT_IMAGE;
        if (StringUtils.hasText(getDockerImageVersion())) {
            int slash = image.lastIndexOf('/');
            int colon = image.lastIndexOf(':');
            if (colon > slash) {
                image = image.substring(0, colon);
            }
            image = image + ":" + getDockerImageVersion();
        }
        return image;
    }

    /**
     * Returns the broker port: the configured value wins over the preset default.
     *
     * @return broker port
     */
    public int resolvePort() {
        return port == null ? DEFAULT_PORT : port;
    }

    /**
     * Returns the embedded ZooKeeper port: the configured value wins over the preset default.
     *
     * @return ZooKeeper port
     */
    public int resolveZookeeperPort() {
        return zookeeperPort == null ? DEFAULT_ZOOKEEPER_PORT : zookeeperPort;
    }

    /**
     * Returns the KRaft cluster id: the configured value wins over {@link #DEFAULT_CLUSTER_ID}.
     *
     * @return cluster id
     */
    public String resolveClusterId() {
        return StringUtils.hasText(clusterId) ? clusterId : DEFAULT_CLUSTER_ID;
    }

    /**
     * Returns the broker startup script: the configured value wins over the mode preset.
     *
     * @return startup script path, or {@code null} for a custom mode
     */
    public String resolveStartScript() {
        if (StringUtils.hasText(startScript)) {
            return startScript;
        }
        return resolveMode().startScript(resolveImage());
    }

    /**
     * Returns the readiness log regex: the configured value wins over the mode preset.
     *
     * @return readiness regex, may be {@code null}
     */
    public String resolveWaitLogMessage() {
        if (StringUtils.hasText(waitLogMessage)) {
            return waitLogMessage;
        }
        return resolveMode().waitLogMessage();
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
     * Returns the environment of the selected mode.
     *
     * @return environment variables, never {@code null}
     */
    public Map<String, String> resolveEnvironment() {
        return resolveMode().environment(this);
    }

    /**
     * Returns the command that waits for the startup script and runs it.
     *
     * @return command, empty for a custom mode
     */
    public List<String> resolveCommand() {
        return resolveMode().command();
    }
}
