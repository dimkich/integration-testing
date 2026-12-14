package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Raw data of a znode read from the server, before serde.
 *
 * @param data      raw node data, may be {@code null}
 * @param ephemeral whether the node is ephemeral
 */
public record ZookeeperRawNode(byte[] data, boolean ephemeral) {
}
