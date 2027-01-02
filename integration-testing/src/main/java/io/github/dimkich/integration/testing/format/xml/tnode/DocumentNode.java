package io.github.dimkich.integration.testing.format.xml.tnode;

class DocumentNode extends Branch {
    private String declaration;

    String getDeclaration() {
        return declaration;
    }

    void setDeclaration(String declaration) {
        this.declaration = declaration;
    }

    @Override
    Node copy() {
        DocumentNode copy = new DocumentNode();
        copy.declaration = declaration;
        for (Node node : content) {
            copy.append(node.copy());
        }
        return copy;
    }
}
