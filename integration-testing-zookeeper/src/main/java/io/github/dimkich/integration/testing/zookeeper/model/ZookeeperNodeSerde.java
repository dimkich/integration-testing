package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Serde boundary of the model.
 * <p>
 * The model works with raw znode data and with logical values, but it does not know how a path is
 * matched against a schema. The infrastructure implements this port, so the model package has no
 * dependency on the schema registry, Spring or the ZooKeeper client. Path management is a separate
 * {@link ZookeeperPathPolicy}, so a consumer that only filters paths does not depend on
 * serialization.
 */
public interface ZookeeperNodeSerde {

    /**
     * Deserializes raw znode data and removes the excluded fields.
     *
     * @param path absolute znode path
     * @param raw  raw node read from the server
     * @return logical node
     */
    ZookeeperNode read(ZookeeperPath path, ZookeeperRawNode raw);

    /**
     * Serializes logical node data into raw bytes.
     *
     * @param path absolute znode path
     * @param node logical node
     * @return serialized bytes, or {@code null} for a node without data
     */
    byte[] write(ZookeeperPath path, ZookeeperNode node);
}
