package io.github.dimkich.integration.testing.format.xml.tnode;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class TNode {
    private final Node node;

    public static TNode create(File file) {
        return new TNode(TNodeReader.read(file));
    }

    public static TNode create(InputStream stream) {
        return new TNode(TNodeReader.read(stream));
    }

    public TNode findChildNode(String name) {
        return getChildNodes()
                .filter(n2 -> n2.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("No such node: " + name));
    }

    public Stream<TNode> findChildNodes(String name) {
        return getChildNodes().filter(n -> n.getName().equals(name));
    }

    public TNode addChild(String name) {
        return new TNode(((ElementNode) node).addElement(name));
    }

    @SuppressWarnings("UnusedReturnValue")
    public TNode addChild(String tag, String value) {
        ElementNode element = ((ElementNode) node).addElement(tag);
        element.setText(value);
        return new TNode(element);
    }

    public TNode addNamespace(String prefix, String uri) {
        ((ElementNode) node).addNamespace(prefix, uri);
        return this;
    }

    public void remove() {
        node.getParent().remove(node);
    }

    public String getName() {
        return node.getName();
    }

    public TNode setName(String newName) {
        ((ElementNode) node).setName(newName);
        return this;
    }

    public String getValue() {
        String text = node.getText();
        return text.isEmpty() ? null : text;
    }

    public TNode setValue(String value) {
        if (value == null) {
            if (node instanceof Branch branch) {
                branch.content.removeIf(n -> n instanceof TextNode || n instanceof CDataNode);
            }
            return this;
        }
        ((ElementNode) node).setText(value);
        return this;
    }

    public String getAttributeValue(String name) {
        if (node instanceof ElementNode element) {
            Attribute attribute = element.findAttribute(name);
            if (attribute != null) {
                return attribute.getValue();
            }
        }
        return null;
    }

    /**
     * Returns all attributes of this node as an ordered map.
     *
     * @return the attributes of the node, empty if the node cannot have attributes
     */
    public Map<String, String> getAttributes() {
        if (node instanceof ElementNode element) {
            Map<String, String> attributes = new LinkedHashMap<>();
            for (Attribute attribute : element.getAttributes()) {
                attributes.put(attribute.getName(), attribute.getValue());
            }
            return attributes;
        }
        return Map.of();
    }

    @SuppressWarnings("UnusedReturnValue")
    public TNode setAttributeValue(String name, String value) {
        ((ElementNode) node).setAttribute(name, value);
        return this;
    }

    /**
     * Removes the attribute with the given name, if present.
     *
     * @param name the attribute name
     * @return this node, for chaining
     */
    @SuppressWarnings("UnusedReturnValue")
    public TNode removeAttribute(String name) {
        if (node instanceof ElementNode element) {
            Attribute attribute = element.findAttribute(name);
            if (attribute != null) {
                element.removeAttribute(attribute);
            }
        }
        return this;
    }

    public Stream<TNode> getChildNodes() {
        if (node instanceof Branch branch) {
            return branch.content.stream()
                    .filter(n -> n instanceof ElementNode)
                    .map(TNode::new);
        }
        return Stream.of();
    }

    @SuppressWarnings("UnusedReturnValue")
    public TNode setChildNodes(Collection<TNode> newChildNodes) {
        ((Branch) node).setContent(newChildNodes.stream().map(tn -> tn.node).toList());
        return this;
    }

    public Stream<TNode> findNodes() {
        if (node instanceof Branch branch) {
            return branch.content.stream()
                    .filter(n -> n instanceof ElementNode)
                    .map(TNode::new)
                    .flatMap(n -> Stream.concat(Stream.of(n), n.findNodes()));
        }
        return Stream.of();
    }

    public Stream<TNode> findNodes(String name) {
        return findNodes().filter(n -> n.getName().equals(name));
    }

    @SneakyThrows
    public void save(File file) {
        save(new FileOutputStream(file));
    }

    @SneakyThrows
    public void save(OutputStream stream) {
        TNodeWriter.write(stream, node);
    }
}
