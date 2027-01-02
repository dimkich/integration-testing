package io.github.dimkich.integration.testing.format.xml.tnode;

import java.util.ArrayList;
import java.util.List;

abstract class Branch extends Node {
    final List<Node> content = new ArrayList<>();

    void append(Node node) {
        content.add(node);
        node.setParent(this);
    }

    void remove(Node node) {
        if (content.remove(node)) {
            node.setParent(null);
        }
    }

    void setContent(List<Node> nodes) {
        for (Node old : content) {
            old.setParent(null);
        }
        content.clear();
        for (Node node : nodes) {
            Node target = node;
            if (node.getParent() != null && node.getParent() != this) {
                target = node.copy();
            }
            append(target);
        }
    }

    @Override
    String getText() {
        StringBuilder text = new StringBuilder();
        for (Node node : content) {
            if (node instanceof TextNode || node instanceof CDataNode) {
                text.append(node.getText());
            }
        }
        return text.toString();
    }
}
