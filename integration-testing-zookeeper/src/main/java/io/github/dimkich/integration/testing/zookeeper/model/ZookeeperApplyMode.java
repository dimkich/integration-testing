package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * How a declaration is reconciled with the managed subtree.
 * <p>
 * A full apply makes the declaration authoritative: entries absent from it are removed. An
 * additive apply writes only the entries of the current part and never removes anything. The mode
 * owns the decision, so the planner, the seeder and the result policy do not carry a plain boolean
 * whose meaning has to be remembered at every call.
 */
public enum ZookeeperApplyMode {

    /**
     * The declaration describes the whole managed subtree; unexpected entries are removed.
     */
    FULL(true),

    /**
     * Only the changed entries are written; everything else is kept.
     */
    ADDITIVE(false);

    private final boolean removesUnexpected;

    ZookeeperApplyMode(boolean removesUnexpected) {
        this.removesUnexpected = removesUnexpected;
    }

    /**
     * Returns whether entries absent from the declaration are removed.
     *
     * @return {@code true} for a full apply
     */
    public boolean removesUnexpected() {
        return removesUnexpected;
    }

    /**
     * Resolves the mode from the boolean flag of the storage contract.
     *
     * @param removeUnexpected whether the caller declares the whole subtree
     * @return matching apply mode
     */
    public static ZookeeperApplyMode of(boolean removeUnexpected) {
        return removeUnexpected ? FULL : ADDITIVE;
    }
}
