package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Result of applying a reconciliation plan: a declaration apply or a managed subtree clear.
 *
 * @param applied  whether at least one write was attempted, including an attempt that failed and
 *                 was followed by a retry
 * @param snapshot state after the operation with its coverage; an additive apply without a
 *                 complete known snapshot, and an empty plan built against a partial retry read,
 *                 can return a partial snapshot, which must not be used as a full baseline;
 *                 {@code null} only when the caller passed no known state and the additive
 *                 declaration was empty
 * @param executed mutations actually sent by the final successful plan; an empty plan when nothing
 *                 was written or when a failed attempt was followed by an empty retry plan
 */
public record ZookeeperApplyResult(boolean applied, ZookeeperSnapshot snapshot,
                                   ZookeeperPlan executed) {

    public ZookeeperApplyResult {
        if (executed == null) {
            throw new IllegalArgumentException("An apply result requires an executed plan");
        }
    }
}
