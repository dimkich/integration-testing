package io.github.dimkich.integration.testing.format.xml.tnode;

import java.util.ArrayList;
import java.util.List;

class NamespaceStack {
    private final List<Namespace> stack = new ArrayList<>();

    void push(Namespace namespace) {
        stack.add(namespace);
    }

    void push(String prefix, String uri) {
        push(Namespace.get(prefix, uri));
    }

    void pop() {
        remove(stack.size() - 1);
    }

    void pop(String prefix) {
        String normalizedPrefix = prefix == null ? "" : prefix;
        for (int i = stack.size() - 1; i >= 0; i--) {
            if (normalizedPrefix.equals(stack.get(i).getPrefix())) {
                remove(i);
                break;
            }
        }
    }

    int size() {
        return stack.size();
    }

    void clear() {
        stack.clear();
    }

    Namespace getNamespace(int index) {
        return stack.get(index);
    }

    Namespace getNamespaceForPrefix(String prefix) {
        String normalizedPrefix = prefix == null ? "" : prefix;
        for (int i = stack.size() - 1; i >= 0; i--) {
            Namespace namespace = stack.get(i);
            if (normalizedPrefix.equals(namespace.getPrefix())) {
                return namespace;
            }
        }
        return null;
    }

    String getURI(String prefix) {
        Namespace namespace = getNamespaceForPrefix(prefix);
        return namespace == null ? null : namespace.getURI();
    }

    Namespace getDefaultNamespace() {
        return getNamespaceForPrefix("");
    }

    boolean contains(Namespace namespace) {
        return namespace == getNamespaceForPrefix(namespace.getPrefix());
    }

    private void remove(int index) {
        stack.remove(index);
    }
}
