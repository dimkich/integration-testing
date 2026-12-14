package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Read port of the model state cache.
 * <p>
 * The source reads exactly the requested coverage with the requested synchronization mode. The
 * storage implements the port with a ZooKeeper client, while the model cache decides what and how
 * to read. The generic {@link Exception} keeps the model free of the ZooKeeper API.
 */
public interface ZookeeperTreeSource {

    /**
     * Reads the managed tree of the given coverage.
     *
     * @param coverage paths to read and whether the whole subtree is covered
     * @param mode     synchronization mode of the read
     * @return read tree carrying the same coverage
     * @throws Exception when the read fails
     */
    ZookeeperTree read(ZookeeperCoverage coverage, ZookeeperReadMode mode) throws Exception;
}
