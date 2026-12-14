package io.github.dimkich.integration.testing.zookeeper.client;

/**
 * Runtime failure of the framework ZooKeeper client.
 */
public class ZookeeperClientException extends RuntimeException {

    /**
     * Creates an exception with a message.
     *
     * @param message error message
     */
    public ZookeeperClientException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and a cause.
     *
     * @param message error message
     * @param cause   original failure
     */
    public ZookeeperClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
