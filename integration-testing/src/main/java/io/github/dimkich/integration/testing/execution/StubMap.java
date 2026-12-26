package io.github.dimkich.integration.testing.execution;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Flat active stub map shared by regular and web stubs.
 * <p>
 * Each key stores a flat list in search order. A test node appends its entries in reverse
 * declaration order when entered, so a backward scan checks the deepest test first and keeps
 * declaration order inside the node. Entries are removed by identity when the node is left.
 *
 * @param <K> lookup key type
 * @param <E> stored stub entry type
 */
public class StubMap<K, E> {
    private final Map<K, List<E>> stubs = new HashMap<>();

    /**
     * Returns a snapshot of the entries list for the key, or {@code null} when nothing matches.
     *
     * @param key lookup key
     * @return entries list in reverse search order
     */
    public synchronized List<E> get(K key) {
        List<E> entries = stubs.get(key);
        return entries == null ? null : new ArrayList<>(entries);
    }

    /**
     * Appends an entry to the tail of the key list.
     *
     * @param key   lookup key
     * @param entry entry to append
     */
    public synchronized void addLast(K key, E entry) {
        stubs.computeIfAbsent(key, k -> new ArrayList<>()).add(entry);
    }

    /**
     * Removes the last entry with the same identity.
     *
     * @param key   lookup key
     * @param entry entry to remove
     */
    public synchronized void remove(K key, E entry) {
        List<E> entries = stubs.get(key);
        if (entries == null) {
            return;
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i) == entry) {
                entries.remove(i);
                if (entries.isEmpty()) {
                    stubs.remove(key);
                }
                return;
            }
        }
    }

    /**
     * Returns whether the map has no keys.
     *
     * @return {@code true} when empty
     */
    public synchronized boolean isEmpty() {
        return stubs.isEmpty();
    }
}
