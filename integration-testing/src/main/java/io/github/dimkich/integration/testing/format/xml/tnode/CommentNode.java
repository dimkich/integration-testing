package io.github.dimkich.integration.testing.format.xml.tnode;

class CommentNode extends Node {
    private final String text;

    CommentNode(String text) {
        this.text = text;
    }

    @Override
    String getText() {
        return text;
    }

    @Override
    Node copy() {
        return new CommentNode(text);
    }
}
