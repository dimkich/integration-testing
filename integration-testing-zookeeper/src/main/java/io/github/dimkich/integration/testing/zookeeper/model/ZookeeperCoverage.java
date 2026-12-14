package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.List;

/**
 * How much of a managed subtree a read or a snapshot covers.
 * <p>
 * A complete coverage means that every managed path was observed, so an entry that is absent from
 * the value is known to be deleted. A partial coverage names the paths that were requested from
 * the server; an absent requested path is a deletion, but paths outside the set are simply
 * unknown.
 * <p>
 * The value replaces the plain {@code complete} flag of a tree and a snapshot. A partial read
 * carries the set of its requested paths itself, so a merge cannot be given a tree and a path set
 * that disagree. Two partial coverages can be combined: their result covers the union of the known
 * paths and is still partial.
 */
public sealed interface ZookeeperCoverage {

    /**
     * Returns whether the whole managed subtree is covered.
     *
     * @return {@code true} for a complete coverage
     */
    boolean isComplete();

    /**
     * Returns the paths whose state is covered.
     *
     * @return requested paths of a partial coverage; empty for a complete one
     */
    ZookeeperPathSet paths();

    /**
     * Combines this coverage with another one.
     *
     * @param other coverage to add
     * @return complete coverage when either side is complete, otherwise the union of both sides
     */
    ZookeeperCoverage mergedWith(ZookeeperCoverage other);

    /**
     * Coverage of a read that observed the whole managed subtree.
     */
    record Complete() implements ZookeeperCoverage {

        @Override
        public boolean isComplete() {
            return true;
        }

        @Override
        public ZookeeperPathSet paths() {
            return new ZookeeperPathSet(List.of());
        }

        @Override
        public ZookeeperCoverage mergedWith(ZookeeperCoverage other) {
            if (other == null) {
                throw new IllegalArgumentException("A coverage merge requires another coverage");
            }
            return this;
        }

        @Override
        public String toString() {
            return "complete";
        }
    }

    /**
     * Coverage of a read that observed the given paths only.
     *
     * @param paths requested paths, not empty
     */
    record Partial(ZookeeperPathSet paths) implements ZookeeperCoverage {

        public Partial {
            if (paths == null || paths.isEmpty()) {
                throw new IllegalArgumentException("A partial coverage requires paths");
            }
        }

        @Override
        public boolean isComplete() {
            return false;
        }

        @Override
        public ZookeeperCoverage mergedWith(ZookeeperCoverage other) {
            if (other == null) {
                throw new IllegalArgumentException("A coverage merge requires another coverage");
            }
            if (other.isComplete()) {
                return other;
            }
            ZookeeperPathSet otherPaths = other.paths();
            if (paths.containsAll(otherPaths)) {
                return this;
            }
            return new Partial(paths.plus(otherPaths));
        }

        @Override
        public String toString() {
            return "partial" + paths;
        }
    }
}
