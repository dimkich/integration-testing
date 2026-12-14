package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;

/**
 * One node of the declared state: an explicit declaration or an implicit parent container.
 *
 * @param path     absolute znode path
 * @param node     logical data and mode
 * @param explicit whether the node is declared directly; implicit parents keep their data
 */
public record ZookeeperDeclaredNode(ZookeeperPath path, ZookeeperNode node,
                                    @Getter boolean explicit) {

    /**
     * Returns whether the declared node is ephemeral.
     *
     * @return {@code true} when the node is ephemeral
     */
    public boolean isEphemeral() {
        return node.isEphemeral();
    }
}
