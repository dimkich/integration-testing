package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import lombok.RequiredArgsConstructor;

/**
 * Resolves the configured managed root into a validated domain value.
 * <p>
 * A blank value means the server root, trailing slashes are removed, and a root inside a reserved
 * subtree is rejected. The resolver is an ordinary instance collaborator, so the domain model does
 * not depend on a static normalization helper.
 */
@RequiredArgsConstructor
public class ZookeeperRootResolver {

    private final ZookeeperReservedPaths reservedPaths;

    /**
     * Normalizes and validates a configured root path.
     *
     * @param root configured root path, may be blank
     * @return validated root
     * @throws IllegalStateException when the root is invalid or reserved
     */
    public ZookeeperRoot resolve(String root) {
        String value = root == null || root.isBlank() ? "/" : root;
        while (value.length() > 1 && value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        ZookeeperPath path;
        try {
            path = new ZookeeperPath(value);
        } catch (IllegalStateException e) {
            throw new IllegalStateException("ZooKeeper root-path '" + root
                    + "' must be an absolute normalized path", e);
        }
        if (reservedPaths.contains(path)) {
            throw new IllegalStateException("ZooKeeper root-path '" + root
                    + "' must not be inside a reserved subtree");
        }
        return new ZookeeperRoot(path);
    }
}
