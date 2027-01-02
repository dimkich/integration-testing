package io.github.dimkich.integration.testing.format.xml.tnode;

final class QName {
    private final String name;
    private final Namespace namespace;
    private String qualifiedName;

    QName(String name, Namespace namespace) {
        this.name = name == null ? "" : name;
        this.namespace = namespace == null ? Namespace.NO_NAMESPACE : namespace;
    }

    String getName() {
        return name;
    }

    Namespace getNamespace() {
        return namespace;
    }

    String getNamespacePrefix() {
        return namespace.getPrefix();
    }

    String getQualifiedName() {
        if (qualifiedName == null) {
            String prefix = namespace.getPrefix();
            qualifiedName = prefix.isEmpty() ? name : prefix + ":" + name;
        }
        return qualifiedName;
    }
}
