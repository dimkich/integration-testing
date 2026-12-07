package io.github.dimkich.integration.testing.kafka.config.container;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;

/**
 * Kafka broker container with advertised listeners bound to the mapped host port.
 * <p>
 * The advertised listeners cannot be configured before the container starts: the host port is
 * assigned by Docker only at startup. The container therefore starts a small wrapper script, like
 * the Testcontainers Kafka containers do. The script exports the real advertised listeners and
 * then runs the broker (starting an embedded ZooKeeper first for the legacy image).
 */
class KafkaBrokerContainer extends GenericContainer<KafkaBrokerContainer> {

    private static final String START_SCRIPT = "/testcontainers_start.sh";

    private static final int START_SCRIPT_MODE = Integer.parseInt("777", 8);

    private static final int BROKER_PORT = 9093;

    private final KafkaContainerProperties properties;

    KafkaBrokerContainer(DockerImageName image, KafkaContainerProperties properties) {
        super(image);
        this.properties = properties;
    }

    @Override
    protected void containerIsStarting(InspectContainerResponse containerInfo) {
        String startScript = properties.resolveStartScript();
        if (startScript == null) {
            return;
        }
        KafkaContainerMode mode = properties.resolveMode();
        String advertisedListeners = "PLAINTEXT://" + getHost() + ":" + getMappedPort(properties.resolvePort())
                + ",BROKER://" + containerInfo.getConfig().getHostName() + ":" + BROKER_PORT;
        String script = "#!/bin/bash\n"
                + "export KAFKA_ADVERTISED_LISTENERS=" + advertisedListeners + "\n"
                + mode.beforeStart(properties)
                + startScript + "\n";
        copyFileToContainer(Transferable.of(script, START_SCRIPT_MODE), START_SCRIPT);
    }
}
