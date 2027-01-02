package io.github.dimkich.integration.testing.format.xml.tnode;

class NamespaceNode extends Node {
    private final Namespace namespace;

    NamespaceNode(Namespace namespace) {
        this.namespace = namespace;
    }

    Namespace getNamespace() {
        return namespace;
    }

    @Override
    Node copy() {
        return new NamespaceNode(namespace);
    }
}
