package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Action that refreshes a cached snapshot after a change check.
 * <p>
 * The value carries both the kind of the action and the data it needs: a deletion names the
 * removed paths, a read names its coverage and synchronization mode. The storage executes the
 * action without combining an action enum with a separate path set.
 */
public sealed interface ZookeeperRefresh {

    /**
     * Returns the kind of the refresh.
     *
     * @return refresh kind
     */
    Kind kind();

    /**
     * Kind of a refresh action.
     */
    enum Kind {
        /** The snapshot is still current. */
        NONE,
        /** Remove the deleted subtrees without reading the server. */
        REMOVE,
        /** Read the covered paths from the server. */
        READ
    }

    /**
     * The snapshot is still current.
     */
    record None() implements ZookeeperRefresh {

        @Override
        public Kind kind() {
            return Kind.NONE;
        }

        @Override
        public String toString() {
            return "none";
        }
    }

    /**
     * Deleted subtrees can be removed without reading the server.
     *
     * @param paths deleted managed paths, not empty
     */
    record Remove(ZookeeperPathSet paths) implements ZookeeperRefresh {

        public Remove {
            if (paths == null || paths.isEmpty()) {
                throw new IllegalArgumentException("A remove refresh requires paths");
            }
        }

        @Override
        public Kind kind() {
            return Kind.REMOVE;
        }

        @Override
        public String toString() {
            return "remove" + paths;
        }
    }

    /**
     * The covered paths must be read from the server.
     *
     * @param coverage paths to read and whether the whole subtree is covered
     * @param mode     synchronization mode of the read
     */
    record Read(ZookeeperCoverage coverage, ZookeeperReadMode mode) implements ZookeeperRefresh {

        public Read {
            if (coverage == null || mode == null) {
                throw new IllegalArgumentException("A read refresh requires a coverage and a mode");
            }
        }

        @Override
        public Kind kind() {
            return Kind.READ;
        }

        @Override
        public String toString() {
            return "read(" + coverage + "," + mode + ")";
        }
    }
}
