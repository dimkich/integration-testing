package io.github.dimkich.integration.testing.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Trie for longest-prefix lookups of stored string prefixes.
 * <p>
 * Prefixes are added once, before lookups start. The trie is not synchronized: it is built
 * during the owner's initialization and is read-only after construction.
 *
 * @param <T> stored value type
 */
public class PrefixTrie<T> {

    private final Node<T> root = new Node<>();

    /**
     * Adds a prefix to the trie.
     *
     * @param prefix prefix to register
     * @param value  value returned for the prefix
     */
    public void insert(String prefix, T value) {
        Node<T> node = root;
        for (int i = 0; i < prefix.length(); i++) {
            node = node.children.computeIfAbsent(prefix.charAt(i), c -> new Node<>());
        }
        node.value = value;
    }

    /**
     * Returns the value of the longest registered prefix of the text.
     *
     * @param text text to look up
     * @return value of the longest prefix, or {@code null} when no prefix matches
     */
    public T findLongest(String text) {
        return findLongest(text, 0);
    }

    /**
     * Returns the value of the longest registered prefix of the text, ignoring matches shorter
     * than the given length.
     *
     * @param text            text to look up
     * @param minPrefixLength minimum length of the matched prefix
     * @return value of the longest prefix, or {@code null} when no prefix matches
     */
    public T findLongest(String text, int minPrefixLength) {
        Node<T> node = root;
        T found = minPrefixLength == 0 ? root.value : null;
        for (int i = 0; i < text.length(); i++) {
            node = node.children.get(text.charAt(i));
            if (node == null) {
                break;
            }
            if (node.value != null && i + 1 >= minPrefixLength) {
                found = node.value;
            }
        }
        return found;
    }

    private static final class Node<T> {
        private final Map<Character, Node<T>> children = new HashMap<>();
        private T value;
    }
}
