package io.github.dimkich.integration.testing.format.xml.tnode;

abstract class Node {
    Branch parent;

    Branch getParent() {
        return parent;
    }

    void setParent(Branch parent) {
        this.parent = parent;
    }

    abstract Node copy();

    String getText() {
        return "";
    }

    String getName() {
        return null;
    }
}
