package io.github.dimkich.integration.testing.zookeeper.client;

/**
 * Resolved batching limits of one ZooKeeper connection.
 * <p>
 * The limits are a value object of the client boundary: the storage and the multi reader do not
 * depend on Spring-bound properties. A non-positive value means the module default, so a
 * connection that does not configure a limit keeps the previous behavior.
 *
 * @param readLevelBatchPaths   maximum paths in one batched level read
 * @param readBatchPaths        maximum paths in one batched partial read
 * @param writeBatchOperations  maximum mutations in one write transaction
 * @param writeBatchBytes       approximate maximum payload of one write transaction
 */
public record ZookeeperBatchSettings(int readLevelBatchPaths, int readBatchPaths,
                                     int writeBatchOperations, int writeBatchBytes) {

    /**
     * Creates the module defaults.
     */
    public ZookeeperBatchSettings() {
        this(0, 0, 0, 0);
    }

    public ZookeeperBatchSettings {
        if (readLevelBatchPaths <= 0) {
            readLevelBatchPaths = 256;
        }
        if (readBatchPaths <= 0) {
            readBatchPaths = 512;
        }
        if (writeBatchOperations <= 0) {
            writeBatchOperations = 512;
        }
        if (writeBatchBytes <= 0) {
            writeBatchBytes = 512 * 1024;
        }
    }
}
