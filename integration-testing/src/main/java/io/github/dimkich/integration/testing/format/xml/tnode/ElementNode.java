package io.github.dimkich.integration.testing.format.xml.tnode;

import java.util.ArrayList;
import java.util.List;

class ElementNode extends Branch {
    private QName qName;
    private final List<Attribute> attributes = new ArrayList<>();

    ElementNode(QName qName) {
        this.qName = qName;
    }

    QName getQName() {
        return qName;
    }

    @Override
    String getName() {
        return qName.getName();
    }

    void setName(String name) {
        this.qName = new QName(name, Namespace.NO_NAMESPACE);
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

    List<Attribute> getAttributes() {
        return attributes;
    }

    Attribute findAttribute(String name) {
        for (Attribute attribute : attributes) {
            if (attribute.getName().equals(name)) {
                return attribute;
            }
        }
        return null;
    }

    void setAttribute(String name, String value) {
        Attribute attribute = findAttribute(name);
        if (value != null) {
            if (attribute == null) {
                attributes.add(new Attribute(new QName(name, Namespace.NO_NAMESPACE), value));
            } else {
                attribute.setValue(value);
            }
        } else if (attribute != null) {
            attributes.remove(attribute);
        }
    }

    void removeAttribute(Attribute attribute) {
        attributes.remove(attribute);
    }

    void setText(String text) {
        content.removeIf(node -> node instanceof TextNode || node instanceof CDataNode);
        append(new TextNode(text));
    }

    ElementNode addElement(String name) {
        int index = name.indexOf(':');
        if (index > 0) {
            String prefix = name.substring(0, index);
            String localName = name.substring(index + 1);
            Namespace namespace = getNamespaceForPrefix(prefix);
            if (namespace == null) {
                throw new IllegalArgumentException("No such namespace prefix: " + prefix);
            }
            ElementNode element = new ElementNode(new QName(localName, namespace));
            append(element);
            return element;
        }
        Namespace namespace = getNamespaceForPrefix("");
        ElementNode element = new ElementNode(new QName(name, namespace));
        append(element);
        return element;
    }

    void addNamespace(String prefix, String uri) {
        append(new NamespaceNode(Namespace.get(prefix, uri)));
    }

    void addText(String text) {
        append(new TextNode(text));
    }

    void addCData(String text) {
        append(new CDataNode(text));
    }

    void addComment(String text) {
        append(new CommentNode(text));
    }

    void addInstruction(String target, String data) {
        append(new InstructionNode(target, data));
    }

    Namespace getNamespaceForPrefix(String prefix) {
        String normalizedPrefix = prefix == null ? "" : prefix;
        if (normalizedPrefix.equals(getNamespacePrefix())) {
            return getNamespace();
        }
        if (normalizedPrefix.equals("xml")) {
            return Namespace.XML_NAMESPACE;
        }
        for (Node node : content) {
            if (node instanceof NamespaceNode namespaceNode
                    && normalizedPrefix.equals(namespaceNode.getNamespace().getPrefix())) {
                return namespaceNode.getNamespace();
            }
        }
        Branch parent = getParent();
        if (parent instanceof ElementNode parentElement) {
            Namespace answer = parentElement.getNamespaceForPrefix(normalizedPrefix);
            if (answer != null) {
                return answer;
            }
        }
        if (normalizedPrefix.isEmpty()) {
            return Namespace.NO_NAMESPACE;
        }
        return null;
    }

    @Override
    Node copy() {
        ElementNode copy = new ElementNode(qName);
        copy.setParent(getParent());
        for (Attribute attribute : attributes) {
            copy.attributes.add(new Attribute(attribute.getQName(), attribute.getValue()));
        }
        for (Node node : content) {
            copy.append(node.copy());
        }
        return copy;
    }
}
