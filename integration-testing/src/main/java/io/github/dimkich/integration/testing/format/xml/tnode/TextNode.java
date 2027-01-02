package io.github.dimkich.integration.testing.format.xml.tnode;

class TextNode extends Node {
    private final String text;

    TextNode(String text) {
        this.text = text;
    }

    @Override
    String getText() {
        return text;
    }

    @Override
    Node copy() {
        return new TextNode(text);
    }
}
