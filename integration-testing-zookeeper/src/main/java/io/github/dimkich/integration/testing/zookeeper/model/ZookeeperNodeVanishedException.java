package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;

/**
 * Exception thrown when a znode disappears between two levels of a breadth-first read.
 * <p>
 * The model reports the vanished path; the storage maps it to the ZooKeeper {@code NoNode}
 * exception and retries the whole read.
 */
@Getter
public final class ZookeeperNodeVanishedException extends RuntimeException {

    private final ZookeeperPath path;

    /**
     * Creates the exception for a vanished path.
     *
     * @param path vanished managed path
     */
    public ZookeeperNodeVanishedException(ZookeeperPath path) {
        super("ZooKeeper node vanished during the read: " + path);
        this.path = path;
    }
}
