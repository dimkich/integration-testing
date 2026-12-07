package io.github.dimkich.integration.testing.kafka.config.container;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Startup mode of a Kafka container.
 * <p>
 * The module supports both Kafka architectures: the legacy ZooKeeper mode, which the previous
 * embedded Kafka used, and KRaft. When the mode is not configured, it is detected from the Docker
 * image: an {@code apache/kafka} image and a {@code confluentinc/cp-kafka} 8.x image start a KRaft
 * broker, a {@code confluentinc/cp-kafka} 7.x image starts an embedded ZooKeeper and a
 * ZooKeeper-based broker. An image that does not identify the architecture requires an explicit
 * mode.
 * <p>
 * {@link #CUSTOM} is never detected: it is selected explicitly and means the user supplies the
 * startup settings through the common container properties instead of a module preset.
 * <p>
 * The mode supplies the broker environment, the startup script path, the readiness message and
 * the extra commands that must run before the broker. The container itself builds the advertised
 * listeners after the mapped port is known.
 */
public enum KafkaContainerMode {

    /**
     * Apache Kafka in KRaft mode.
     */
    KRAFT(".*Transitioning from RECOVERY to RUNNING.*", "/etc/kafka/docker/run") {
        @Override
        Map<String, String> environment(KafkaContainerProperties properties) {
            Map<String, String> env = new LinkedHashMap<>();
            env.put("CLUSTER_ID", properties.resolveClusterId());
            env.put("KAFKA_NODE_ID", "1");
            env.put("KAFKA_PROCESS_ROLES", "broker,controller");
            env.put("KAFKA_CONTROLLER_LISTENER_NAMES", "CONTROLLER");
            env.put("KAFKA_LISTENER_SECURITY_PROTOCOL_MAP",
                    "BROKER:PLAINTEXT,PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT");
            env.put("KAFKA_INTER_BROKER_LISTENER_NAME", "BROKER");
            env.put("KAFKA_LISTENERS", "PLAINTEXT://0.0.0.0:" + properties.resolvePort()
                    + ",BROKER://0.0.0.0:9093,CONTROLLER://0.0.0.0:9094");
            env.put("KAFKA_CONTROLLER_QUORUM_VOTERS", "1@localhost:9094");
            env.put("KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR", "1");
            env.put("KAFKA_OFFSETS_TOPIC_NUM_PARTITIONS", "1");
            env.put("KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR", "1");
            env.put("KAFKA_TRANSACTION_STATE_LOG_MIN_ISR", "1");
            env.put("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0");
            env.put("KAFKA_LOG_FLUSH_INTERVAL_MESSAGES", "9223372036854775807");
            return env;
        }

        @Override
        String startScript(String image) {
            return image.contains("confluentinc/") ? "/etc/confluent/docker/run" : "/etc/kafka/docker/run";
        }
    },

    /**
     * Kafka with an embedded ZooKeeper, matching the previous embedded Kafka behavior.
     */
    ZOOKEEPER(".*\\[KafkaServer.*\\] started.*", "/etc/confluent/docker/run") {
        @Override
        Map<String, String> environment(KafkaContainerProperties properties) {
            Map<String, String> env = new LinkedHashMap<>();
            env.put("KAFKA_BROKER_ID", "1");
            env.put("KAFKA_ZOOKEEPER_CONNECT", "localhost:" + properties.resolveZookeeperPort());
            env.put("KAFKA_LISTENERS", "PLAINTEXT://0.0.0.0:" + properties.resolvePort()
                    + ",BROKER://0.0.0.0:9093");
            env.put("KAFKA_LISTENER_SECURITY_PROTOCOL_MAP", "BROKER:PLAINTEXT,PLAINTEXT:PLAINTEXT");
            env.put("KAFKA_INTER_BROKER_LISTENER_NAME", "BROKER");
            env.put("KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR", "1");
            env.put("KAFKA_OFFSETS_TOPIC_NUM_PARTITIONS", "1");
            env.put("KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR", "1");
            env.put("KAFKA_TRANSACTION_STATE_LOG_MIN_ISR", "1");
            env.put("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0");
            env.put("KAFKA_CONFLUENT_SUPPORT_METRICS_ENABLE", "false");
            return env;
        }

        @Override
        String beforeStart(KafkaContainerProperties properties) {
            return "echo '' > /etc/confluent/docker/ensure\n"
                    + "echo 'clientPort=" + properties.resolveZookeeperPort() + "' > zookeeper.properties\n"
                    + "echo 'dataDir=/var/lib/zookeeper/data' >> zookeeper.properties\n"
                    + "echo 'dataLogDir=/var/lib/zookeeper/log' >> zookeeper.properties\n"
                    + "zookeeper-server-start zookeeper.properties &\n";
        }
    },

    /**
     * Custom image: the image starts itself, all startup settings are supplied by the user.
     */
    CUSTOM(null, null) {
        @Override
        Map<String, String> environment(KafkaContainerProperties properties) {
            return Map.of();
        }
    };

    private final String waitLogMessage;
    private final String startScript;

    KafkaContainerMode(String waitLogMessage, String startScript) {
        this.waitLogMessage = waitLogMessage;
        this.startScript = startScript;
    }

    /**
     * Detects the mode by the Docker image name.
     *
     * @param image resolved Docker image
     * @return detected mode, never {@link #CUSTOM}
     * @throws IllegalStateException when the image does not identify the Kafka architecture
     */
    static KafkaContainerMode detect(String image) {
        if (image.contains("apache/kafka")) {
            return KRAFT;
        }
        Integer major = image.contains("confluentinc/") ? confluentMajor(image) : null;
        if (major == null) {
            throw new IllegalStateException("Cannot determine Kafka startup mode for image '" + image
                    + "': set integration.testing.kafka.connections.<name>.container.mode"
                    + " to zookeeper, kraft or custom");
        }
        return major >= 8 ? KRAFT : ZOOKEEPER;
    }

    /**
     * Returns the major version of a Confluent image tag, ignoring a digest.
     *
     * @param image Docker image name
     * @return major version, or {@code null} when the tag is missing or not numeric
     */
    private static Integer confluentMajor(String image) {
        int digest = image.indexOf('@');
        String tagged = digest < 0 ? image : image.substring(0, digest);
        int colon = tagged.lastIndexOf(':');
        if (colon < tagged.lastIndexOf('/')) {
            return null;
        }
        String tag = tagged.substring(colon + 1);
        int digits = 0;
        while (digits < tag.length() && Character.isDigit(tag.charAt(digits))) {
            digits++;
        }
        if (digits == 0) {
            return null;
        }
        try {
            return Integer.valueOf(tag.substring(0, digits));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Returns the environment of the mode.
     *
     * @param properties container settings
     * @return environment variables, never {@code null}
     */
    abstract Map<String, String> environment(KafkaContainerProperties properties);

    /**
     * Returns commands that must run before the broker starts, for example an embedded ZooKeeper.
     *
     * @param properties container settings
     * @return shell commands, empty when nothing has to run before the broker
     */
    String beforeStart(KafkaContainerProperties properties) {
        return "";
    }

    String waitLogMessage() {
        return waitLogMessage;
    }

    String startScript(String image) {
        return startScript;
    }

    boolean isKnown() {
        return startScript != null;
    }

    /**
     * Returns the command that waits for the startup script and runs it.
     *
     * @return command, empty for a custom mode
     */
    List<String> command() {
        if (!isKnown()) {
            return List.of();
        }
        return List.of("sh", "-c",
                "while [ ! -f /testcontainers_start.sh ]; do sleep 0.1; done; /testcontainers_start.sh");
    }
}
