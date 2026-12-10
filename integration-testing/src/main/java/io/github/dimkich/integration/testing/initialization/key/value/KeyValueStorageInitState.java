package io.github.dimkich.integration.testing.initialization.key.value;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage;
import lombok.Getter;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents the state of key-value storage initialization for integration tests.
 * This class maintains a mapping of {@link KeyValueDataStorage} instances to their
 * corresponding {@link StorageState}, which holds the declared content of the storage and
 * provides merging and difference operations for the state stack.
 * <p>
 * A declaration is the complete content of the storage. Merging an empty declaration resets
 * the accumulated content of its storage; a non-empty declaration adds or overrides entries.
 * The difference between two states yields the entries declared since the previous state,
 * which is how a test part applies only its own declarations.
 *
 * @author dimkich
 * @see TestInitState
 * @see KeyValueStorageInit
 * @see KeyValueDataStorage
 */
@Getter
@ToString
@Slf4j
public class KeyValueStorageInitState implements TestInitState<KeyValueStorageInitState> {
    /**
     * Declared content by storage. An empty entry declares the storage empty.
     */
    private final Map<KeyValueDataStorage, StorageState> storageStates = new LinkedHashMap<>();

    /**
     * Creates a new state from a storage and a declaration.
     *
     * @param storage  the key-value storage to initialize
     * @param init     the initialization configuration
     * @return a state instance containing the storage and its declared content
     */
    static KeyValueStorageInitState of(KeyValueDataStorage storage, KeyValueStorageInit init) {
        KeyValueStorageInitState state = new KeyValueStorageInitState();
        state.storageStates.put(storage, StorageState.of(init));
        return state;
    }

    /**
     * Creates a state that declares the storage empty.
     *
     * @param storage the key-value storage to declare empty
     * @return a state instance containing an empty declaration for the storage
     */
    static KeyValueStorageInitState empty(KeyValueDataStorage storage) {
        KeyValueStorageInitState state = new KeyValueStorageInitState();
        state.storageStates.put(storage, new StorageState());
        return state;
    }

    /**
     * Merges this state with another state instance.
     * <p>
     * For each storage in the provided state:
     * <ul>
     *   <li>If the storage does not exist in this state, its state is copied</li>
     *   <li>If the storage already exists, its state is merged with the existing state</li>
     * </ul>
     *
     * @param state the state to merge with this state
     * @return this state instance after merging (for method chaining)
     */
    @Override
    public KeyValueStorageInitState merge(KeyValueStorageInitState state) {
        for (Map.Entry<KeyValueDataStorage, StorageState> entry : state.storageStates.entrySet()) {
            storageStates.compute(entry.getKey(),
                    (k, v) -> v == null ? entry.getValue().copy() : v.merge(entry.getValue()));
        }
        return this;
    }

    /**
     * Creates a deep copy of this state instance.
     *
     * @return a new state instance that is a deep copy of this state
     */
    @Override
    public KeyValueStorageInitState copy() {
        KeyValueStorageInitState copy = new KeyValueStorageInitState();
        storageStates.forEach((k, v) -> copy.storageStates.put(k, v.copy()));
        return copy;
    }

    /**
     * Applies the accumulated declarations to their storages.
     * <p>
     * A full apply makes the declaration authoritative: the storage removes entries absent from it
     * and restores the declared entries. An additive apply, used by test parts, writes only the
     * entries declared since the previous state.
     *
     * @param previous         previously applied state, used by an additive apply
     * @param removeUnexpected whether entries absent from the declaration are removed
     * @throws Exception if applying a declaration fails
     */
    public void apply(KeyValueStorageInitState previous, boolean removeUnexpected) throws Exception {
        for (Map.Entry<KeyValueDataStorage, StorageState> entry : storageStates.entrySet()) {
            StorageState state = entry.getValue();
            StorageState previousState = previous == null ? null : previous.storageStates.get(entry.getKey());
            Map<Object, Object> changed = previousState == null
                    ? state.getMap() : state.difference(previousState);
            log.debug("Storage {} is applied: removeUnexpected={}, declared={}, changed={}",
                    entry.getKey().getName(), removeUnexpected, state.getMap().size(), changed.size());
            entry.getKey().applyInit(state.getMap(), changed, removeUnexpected);
        }
    }

    /**
     * Declared content of a single key-value storage.
     * <p>
     * The map is the complete content declared by the accumulated inits. An empty map is an
     * authoritative declaration of emptiness, not an absent declaration.
     */
    @Getter
    static class StorageState {
        /**
         * Declared key-value pairs; never {@code null}.
         */
        private Map<Object, Object> map = new LinkedHashMap<>();

        /**
         * Creates a storage state from an initialization configuration.
         *
         * @param init the initialization configuration
         * @return a storage state with a copy of the declared map
         */
        @SuppressWarnings("unchecked")
        static StorageState of(KeyValueStorageInit init) {
            StorageState storageState = new StorageState();
            if (init.getMap() != null) {
                storageState.map = new LinkedHashMap<>((Map<Object, Object>) init.getMap());
            }
            return storageState;
        }

        /**
         * Merges another declaration into this state.
         * <p>
         * An empty declaration replaces the accumulated content, because it declares the storage
         * empty; a non-empty declaration overrides entries with the same keys.
         *
         * @param state the storage state to merge
         * @return this storage state after merging (for method chaining)
         */
        StorageState merge(StorageState state) {
            if (state.map.isEmpty()) {
                map.clear();
            } else {
                map.putAll(state.map);
            }
            return this;
        }

        /**
         * Returns the entries declared since the previous state.
         *
         * @param previous previous declared state
         * @return new or changed entries
         */
        Map<Object, Object> difference(StorageState previous) {
            Map<Object, Object> difference = new LinkedHashMap<>();
            map.forEach((key, value) -> {
                Object previousValue = previous.map.get(key);
                if (previousValue != value && !Objects.equals(value, previousValue)) {
                    difference.put(key, value);
                }
            });
            return difference;
        }

        /**
         * Creates a copy of this storage state.
         *
         * @return a copy with the same declared entries
         */
        StorageState copy() {
            StorageState copy = new StorageState();
            copy.map.putAll(map);
            return copy;
        }
    }
}
