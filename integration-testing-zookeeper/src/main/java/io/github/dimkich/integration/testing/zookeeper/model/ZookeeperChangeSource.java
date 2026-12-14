package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Change port of the model state cache.
 * <p>
 * The source reports whether the managed subtree changed since the previous check, whether change
 * tracking is active, and accepts the framework's own executed writes as credited events. The
 * storage implements the port with a persistent watch and a barrier; the model cache only consumes
 * the resulting change vocabulary.
 */
public interface ZookeeperChangeSource {

    /**
     * Starts change tracking. The method is idempotent.
     */
    void start();

    /**
     * Checks whether the managed subtree changed since the previous check.
     *
     * @return change result
     */
    ZookeeperChange check();

    /**
     * Returns whether change tracking is active and its watch is working.
     *
     * @return {@code true} when the cache can rely on the tracker
     */
    boolean isActive();

    /**
     * Credits the writes of an executed plan.
     *
     * @param plan executed plan
     */
    void credit(ZookeeperPlan plan);
}
