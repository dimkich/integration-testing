package io.github.dimkich.integration.testing.zookeeper.config;

import lombok.Data;

/**
 * Batching limits of one ZooKeeper connection.
 * <p>
 * The values are resolved once into {@link io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings}.
 * A null or non-positive value means the module default, so a connection inherits a global limit
 * that it does not override.
 */
@Data
public class ZookeeperBatchProperties {

    /**
     * Maximum paths in one batched level read; non-positive means the default.
     */
    private Integer readLevelPaths;

    /**
     * Maximum paths in one batched partial read; non-positive means the default.
     */
    private Integer readPaths;

    /**
     * Maximum mutations in one write transaction; non-positive means the default.
     */
    private Integer writeOperations;

    /**
     * Approximate maximum payload of one write transaction in bytes; non-positive means the
     * default.
     */
    private Integer writeBytes;
}
