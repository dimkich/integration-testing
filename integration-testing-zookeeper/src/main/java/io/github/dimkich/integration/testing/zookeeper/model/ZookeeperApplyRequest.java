package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Requested reconciliation of a managed subtree.
 * <p>
 * The request bundles the validated complete declaration, the entries that must be written and the
 * apply mode. The planner therefore receives one value instead of a declaration, a changed subset
 * and a mode whose combination it has to interpret itself.
 * <p>
 * The request also owns the read coverage: a full apply observes the whole managed subtree, while
 * an additive apply reads only the paths it is going to write.
 *
 * @param declared complete declared state; used to find unexpected nodes
 * @param changed  entries new or changed since the previous declaration; ignored by a full apply
 * @param mode     whether the declaration is authoritative
 */
public record ZookeeperApplyRequest(ZookeeperDeclaration declared,
                                    ZookeeperDeclaration changed,
                                    ZookeeperApplyMode mode) {

    public ZookeeperApplyRequest {
        if (declared == null || changed == null || mode == null) {
            throw new IllegalArgumentException("An apply request requires declarations and a mode");
        }
    }

    /**
     * Returns whether the declaration describes the whole managed subtree.
     *
     * @return {@code true} for a full apply
     */
    public boolean isAuthoritative() {
        return mode.removesUnexpected();
    }

    /**
     * Returns the declaration whose entries must be created or updated.
     *
     * @return complete declaration for a full apply, changed entries for an additive one
     */
    public ZookeeperDeclaration nodesToApply() {
        return isAuthoritative() ? declared : changed;
    }

    /**
     * Returns the paths that the apply may write.
     *
     * @return paths of the entries to apply
     */
    public ZookeeperPathSet pathsToApply() {
        return nodesToApply().getPaths();
    }

    /**
     * Returns the coverage that must be read before planning.
     *
     * @return complete coverage for a full apply, the paths to apply for an additive one
     */
    public ZookeeperCoverage readCoverage() {
        if (isAuthoritative()) {
            return new ZookeeperCoverage.Complete();
        }
        if (changed.isEmpty()) {
            throw new IllegalStateException("An empty additive apply has nothing to read");
        }
        return new ZookeeperCoverage.Partial(changed.getPaths());
    }
}
