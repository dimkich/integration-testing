package io.github.dimkich.integration.testing.format.xml.tnode;

final class Attribute {
    private final QName qName;
    private String value;

    Attribute(QName qName, String value) {
        this.qName = qName;
        this.value = value;
    }

    QName getQName() {
        return qName;
    }

    String getName() {
        return qName.getName();
    }

    String getQualifiedName() {
        return qName.getQualifiedName();
    }

    Namespace getNamespace() {
        return qName.getNamespace();
    }

    String getNamespacePrefix() {
        return qName.getNamespacePrefix();
    }

    String getValue() {
        return value;
    }

    void setValue(String value) {
        this.value = value;
    }
}
