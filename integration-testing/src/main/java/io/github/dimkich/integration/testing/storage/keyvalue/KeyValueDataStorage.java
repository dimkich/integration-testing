package io.github.dimkich.integration.testing.storage.keyvalue;

import io.github.dimkich.integration.testing.TestDataStorage;

import java.util.Map;

/**
 * {@link TestDataStorage} implementation that works with key-value data.
 * <p>
 * Implementations are responsible for storing, reconciling and clearing arbitrary
 * key-value pairs used in integration tests.
 */
public interface KeyValueDataStorage extends TestDataStorage {

    /**
     * Applies a declared state to the storage.
     * <p>
     * A full apply makes the declaration authoritative: the implementation removes entries absent
     * from {@code declared} and writes the declared entries. An additive apply, used by test
     * parts, writes only {@code changed} and removes nothing.
     * <p>
     * {@code changed} contains the entries new or changed since the previous declaration. A full
     * apply also passes it, so an implementation can skip rewriting a large declaration and write
     * only the new entries plus the entries changed by the application.
     *
     * @param declared         complete declared state
     * @param changed          entries new or changed since the previous declaration
     * @param removeUnexpected whether entries absent from the declaration are removed
     * @throws Exception if the data cannot be stored
     */
    @SuppressWarnings("RedundantThrows")
    void applyInit(Map<Object, Object> declared, Map<Object, Object> changed, boolean removeUnexpected)
            throws Exception;

    /**
     * Removes all data from the underlying storage.
     *
     * @throws Exception if the storage cannot be cleared
     */
    @SuppressWarnings("RedundantThrows")
    void clearAll() throws Exception;
}
