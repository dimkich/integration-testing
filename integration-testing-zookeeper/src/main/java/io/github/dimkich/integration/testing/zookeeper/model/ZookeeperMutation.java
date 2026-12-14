package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * One planned change of a managed subtree.
 * <p>
 * A mutation is the unit of a reconciliation plan: the seeder compares the declared state with
 * the current tree and produces the minimal ordered list of creates, updates and deletes. The
 * client maps the list to a batched ZooKeeper request, so the number of network round trips does
 * not grow with the number of changed nodes.
 * <p>
 * The type of the mutation carries its data: a creation and an update have raw znode data, while a
 * deletion has only a path. The data of a creation or an update may be {@code null}, which means a
 * znode without data. A creation also records whether its data was declared explicitly, so the
 * executor can enforce declared data after a concurrent creation without a separate declaration.
 */
public sealed interface ZookeeperMutation {

    /**
     * Returns the absolute path of the changed znode.
     *
     * @return absolute znode path
     */
    ZookeeperPath path();

    /**
     * Returns the kind of the change.
     * <p>
     * The discriminator keeps execution switches exhaustive: Java 17 does not support a pattern
     * switch over a sealed interface without preview features.
     *
     * @return kind of the change
     */
    Kind kind();

    /**
     * Creates a node that does not exist.
     *
     * @param path      absolute znode path
     * @param data      raw data, may be {@code null}
     * @param ephemeral whether the node is ephemeral
     * @param explicit  whether the data was declared directly; an implicit parent accepts a
     *                  concurrent creation instead of overwriting its data
     */
    record Create(ZookeeperPath path, byte[] data, boolean ephemeral,
                  boolean explicit) implements ZookeeperMutation {

        public Create {
            requirePath(path);
        }

        @Override
        public Kind kind() {
            return Kind.CREATE;
        }
    }

    /**
     * Replaces the data of an existing node.
     *
     * @param path      absolute znode path
     * @param data      raw data, may be {@code null}
     * @param ephemeral expected mode of the node after the update
     */
    record Update(ZookeeperPath path, byte[] data, boolean ephemeral) implements ZookeeperMutation {

        public Update {
            requirePath(path);
        }

        @Override
        public Kind kind() {
            return Kind.UPDATE;
        }
    }

    /**
     * Removes an existing node.
     *
     * @param path absolute znode path
     */
    record Delete(ZookeeperPath path) implements ZookeeperMutation {

        public Delete {
            requirePath(path);
        }

        @Override
        public Kind kind() {
            return Kind.DELETE;
        }
    }

    /**
     * Kind of a planned change.
     */
    enum Kind {
        /** Creates a node that does not exist. */
        CREATE,
        /** Replaces the data of an existing node. */
        UPDATE,
        /** Removes an existing node. */
        DELETE
    }

    private static void requirePath(ZookeeperPath path) {
        if (path == null) {
            throw new IllegalArgumentException("A mutation requires a path");
        }
    }
}
