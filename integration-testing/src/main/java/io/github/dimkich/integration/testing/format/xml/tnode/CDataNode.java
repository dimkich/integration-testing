package io.github.dimkich.integration.testing.format.xml.tnode;

class CDataNode extends Node {
    private final String text;

    CDataNode(String text) {
        this.text = text;
    }

    @Override
    String getText() {
        return text;
    }

    @Override
    Node copy() {
        return new CDataNode(text);
    }
}
