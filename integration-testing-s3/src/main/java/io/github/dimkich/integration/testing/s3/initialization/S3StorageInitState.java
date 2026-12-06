package io.github.dimkich.integration.testing.s3.initialization;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Accumulated state of {@link S3StorageInit} declarations for the current test.
 * <p>
 * The state keeps one declared seed set per storage. A non-empty declaration merges into the set
 * of its storage by bucket and key, so a case can add one fixture to a shared container seed. An
 * empty declaration replaces the set of its storage with an empty one, so the managed buckets are
 * declared empty; inside a test part such a reset adds nothing.
 */
@ToString
@Slf4j
public class S3StorageInitState implements TestInitState<S3StorageInitState> {

    /** Declared seed sets by storage; an empty set declares empty managed buckets. */
    private final Map<S3DataStorage, S3SeedSet> storages = new LinkedHashMap<>();

    /**
     * Creates a state from a single init declaration.
     *
     * @param storage target storage
     * @param init    init declaration
     * @return new state
     */
    static S3StorageInitState of(S3DataStorage storage, S3StorageInit init) {
        S3StorageInitState state = new S3StorageInitState();
        state.storages.put(storage, S3SeedSet.of(init));
        return state;
    }

    /**
     * Creates a state that declares the managed buckets of a storage empty.
     *
     * @param storage target storage
     * @return state with an empty declared seed set
     */
    static S3StorageInitState empty(S3DataStorage storage) {
        S3StorageInitState state = new S3StorageInitState();
        state.storages.put(storage, S3SeedSet.empty());
        return state;
    }

    @Override
    public S3StorageInitState merge(S3StorageInitState state) {
        state.storages.forEach((storage, seeds) ->
                storages.compute(storage, (name, current) ->
                        current == null ? seeds.copy() : current.merge(seeds)));
        return this;
    }

    @Override
    public S3StorageInitState copy() {
        S3StorageInitState copy = new S3StorageInitState();
        storages.forEach((storage, seeds) -> copy.storages.put(storage, seeds.copy()));
        return copy;
    }

    /**
     * Applies the accumulated declarations to their storages.
     * <p>
     * A full apply restores every declared storage: the declared buckets and objects are created
     * and objects and discovered buckets absent from the declaration are deleted. An additive
     * apply, used by test parts, creates only the buckets and objects declared since the previous
     * state and deletes nothing.
     *
     * @param previous         previously applied state, used by an additive apply
     * @param removeUnexpected whether objects absent from the declaration are deleted
     * @throws Exception when S3 or the serde fails
     */
    public void apply(S3StorageInitState previous, boolean removeUnexpected) throws Exception {
        for (Map.Entry<S3DataStorage, S3SeedSet> entry : storages.entrySet()) {
            S3SeedSet seeds = entry.getValue();
            if (!removeUnexpected) {
                S3SeedSet previousSeeds = previous == null ? S3SeedSet.empty()
                        : previous.storages.getOrDefault(entry.getKey(), S3SeedSet.empty());
                seeds = seeds.difference(previousSeeds);
            }
            log.debug("Applying S3 init: storage={}, removeUnexpected={}, buckets={}, objects={}",
                    entry.getKey().getName(), removeUnexpected, seeds.getBuckets().size(),
                    seeds.getObjects().size());
            entry.getKey().applyInit(seeds.getBuckets(), seeds.getObjects(), removeUnexpected);
        }
    }
}
