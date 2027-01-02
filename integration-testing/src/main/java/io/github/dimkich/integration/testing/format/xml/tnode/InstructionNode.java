package io.github.dimkich.integration.testing.format.xml.tnode;

class InstructionNode extends Node {
    private final String target;
    private final String data;

    InstructionNode(String target, String data) {
        this.target = target;
        this.data = data;
    }

    String getTarget() {
        return target;
    }

    String getData() {
        return data;
    }

    @Override
    Node copy() {
        return new InstructionNode(target, data);
    }
}
