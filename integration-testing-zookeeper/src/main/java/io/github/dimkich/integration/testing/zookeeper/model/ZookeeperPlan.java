package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Ordered list of changes that turns the current tree into the declared state.
 * <p>
 * Deletes go bottom-up, creates and updates go top-down, so a single transaction can replace a
 * whole subtree. A full apply also removes nodes absent from the declaration; an additive apply
 * only processes the declared entries and never touches anything else.
 * <p>
 * The plan is a pure value: the planning logic lives in {@link ZookeeperPlanner}, and the storage
 * decides how to execute the mutations and how to recover from a concurrent change.
 * {@link ZookeeperSnapshot#applied(ZookeeperPlan, ZookeeperNodeSerde)} folds the executed plan into
 * the next state, so the plan is the single source of truth for both requests and baseline. The
 * typed views of the plan keep the execution switches out of the callers.
 *
 * @param mutations ordered changes
 */
public record ZookeeperPlan(List<ZookeeperMutation> mutations) {

    public ZookeeperPlan {
        if (mutations == null) {
            throw new IllegalArgumentException("A plan requires mutations");
        }
        mutations = List.copyOf(mutations);
    }

    /**
     * Returns whether the plan contains no changes.
     *
     * @return {@code true} when the tree already matches the declaration
     */
    public boolean isEmpty() {
        return mutations.isEmpty();
    }

    /**
     * Returns whether the plan contains exactly one change.
     *
     * @return {@code true} for a single mutation
     */
    public boolean isSingle() {
        return mutations.size() == 1;
    }

    /**
     * Returns whether the plan contains at least one change and all of them are deletes.
     *
     * @return {@code true} for a non-empty delete-only plan
     */
    public boolean isDeleteOnly() {
        if (mutations.isEmpty()) {
            return false;
        }
        for (ZookeeperMutation mutation : mutations) {
            if (mutation.kind() != ZookeeperMutation.Kind.DELETE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns the delete mutations in plan order.
     *
     * @return immutable delete list
     */
    public List<ZookeeperMutation.Delete> deletes() {
        List<ZookeeperMutation.Delete> deletes = new ArrayList<>(mutations.size());
        for (ZookeeperMutation mutation : mutations) {
            if (mutation.kind() == ZookeeperMutation.Kind.DELETE) {
                deletes.add((ZookeeperMutation.Delete) mutation);
            }
        }
        return List.copyOf(deletes);
    }

    /**
     * Returns the creation mutations in plan order.
     *
     * @return immutable creation list
     */
    public List<ZookeeperMutation.Create> creates() {
        List<ZookeeperMutation.Create> creates = new ArrayList<>(mutations.size());
        for (ZookeeperMutation mutation : mutations) {
            if (mutation.kind() == ZookeeperMutation.Kind.CREATE) {
                creates.add((ZookeeperMutation.Create) mutation);
            }
        }
        return List.copyOf(creates);
    }

    /**
     * Returns the update mutations in plan order.
     *
     * @return immutable update list
     */
    public List<ZookeeperMutation.Update> updates() {
        List<ZookeeperMutation.Update> updates = new ArrayList<>(mutations.size());
        for (ZookeeperMutation mutation : mutations) {
            if (mutation.kind() == ZookeeperMutation.Kind.UPDATE) {
                updates.add((ZookeeperMutation.Update) mutation);
            }
        }
        return List.copyOf(updates);
    }

    /**
     * Returns the create and update mutations in plan order.
     *
     * @return immutable write list
     */
    public List<ZookeeperMutation> writes() {
        List<ZookeeperMutation> writes = new ArrayList<>(mutations.size());
        for (ZookeeperMutation mutation : mutations) {
            if (mutation.kind() != ZookeeperMutation.Kind.DELETE) {
                writes.add(mutation);
            }
        }
        return List.copyOf(writes);
    }
}
