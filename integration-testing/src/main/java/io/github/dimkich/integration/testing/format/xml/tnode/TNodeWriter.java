package io.github.dimkich.integration.testing.format.xml.tnode;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.StringTokenizer;

/**
 * Formats the node tree following the layout rules of XML test data:
 * four-space indent, newlines between elements, trimmed mixed content and the
 * {@code type} attribute first.
 */
class TNodeWriter {
    private static final String INDENT = "    ";
    private static final String LINE_SEPARATOR = System.lineSeparator();
    private static final Comparator<Attribute> TYPE_FIRST = (a1, a2) -> {
        if ("type".equals(a1.getName())) {
            return -1;
        }
        if ("type".equals(a2.getName())) {
            return 1;
        }
        return 0;
    };

    private final Writer writer;
    private final NamespaceStack namespaceStack = new NamespaceStack();
    private int indentLevel;
    private boolean textLast;
    private boolean preserve;
    private boolean trimText = true;

    TNodeWriter(Writer writer) {
        this.writer = writer;
        namespaceStack.push(Namespace.NO_NAMESPACE);
    }

    static void write(OutputStream stream, Node node) throws IOException {
        try (Writer out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
            TNodeWriter nodeWriter = new TNodeWriter(out);
            nodeWriter.writeNode(node);
            out.flush();
        }
    }

    private void writeNode(Node node) throws IOException {
        if (node instanceof ElementNode element) {
            writeElement(element);
        } else if (node instanceof TextNode text) {
            writeNodeText(text);
        } else if (node instanceof CDataNode cdata) {
            writeCDATA(cdata.getText());
        } else if (node instanceof CommentNode comment) {
            writeComment(comment.getText());
        } else if (node instanceof InstructionNode instruction) {
            writeInstruction(instruction);
        } else if (node instanceof DocumentNode document) {
            writeDocument(document);
        }
    }

    private void writeDocument(DocumentNode document) throws IOException {
        writeDeclaration(document);
        for (Node node : document.content) {
            writeNode(node);
        }
        writePrintln();
    }

    private void writeDeclaration(DocumentNode document) throws IOException {
        String declaration = Objects.requireNonNullElse(document.getDeclaration(),
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        writer.write(declaration);
    }

    private void writeElement(ElementNode element) throws IOException {
        int size = element.content.size();
        String qualifiedName = element.getQualifiedName();

        writePrintln();
        indent();

        writer.write("<");
        writer.write(qualifiedName);

        int previouslyDeclaredNamespaces = namespaceStack.size();
        Namespace namespace = element.getNamespace();
        if (isNamespaceDeclaration(namespace)) {
            namespaceStack.push(namespace);
            writeNamespace(namespace);
        }

        boolean textOnly = true;
        int contentCount = size;
        for (int i = 0; i < size; i++) {
            Node node = element.content.get(i);
            if (node instanceof NamespaceNode namespaceNode) {
                Namespace additional = namespaceNode.getNamespace();
                if (isNamespaceDeclaration(additional)) {
                    namespaceStack.push(additional);
                    writeNamespace(additional);
                    contentCount--;
                }
            } else if (node instanceof ElementNode || node instanceof CommentNode) {
                textOnly = false;
            }
        }

        writeAttributes(element);
        textLast = false;

        if (contentCount <= 0) {
            writer.write("/>");
        } else {
            writer.write(">");
            if (textOnly) {
                writeElementContent(element);
            } else {
                indentLevel++;
                writeElementContent(element);
                indentLevel--;
                writePrintln();
                indent();
            }
            writer.write("</");
            writer.write(qualifiedName);
            writer.write(">");
        }

        while (namespaceStack.size() > previouslyDeclaredNamespaces) {
            namespaceStack.pop();
        }
        textLast = false;
    }

    private void writeElementContent(ElementNode element) throws IOException {
        boolean previousTrimText = trimText;
        if (isTextOnlyContent(element)) {
            trimText = false;
        }
        try {
            writeContent(element);
        } finally {
            trimText = previousTrimText;
        }
    }

    private boolean isTextOnlyContent(ElementNode element) {
        for (Node node : element.content) {
            if (!(node instanceof TextNode)) {
                return false;
            }
        }
        return true;
    }

    private void writeContent(ElementNode element) throws IOException {
        boolean trim = trimText;
        boolean oldPreserve = preserve;
        if (trim) {
            preserve = isElementSpacePreserved(element);
            trim = !preserve;
        }
        if (trim) {
            writeTrimmedContent(element);
        } else {
            for (Node node : element.content) {
                writeNode(node);
            }
        }
        preserve = oldPreserve;
    }

    private void writeTrimmedContent(ElementNode element) throws IOException {
        TextNode lastTextNode = null;
        StringBuilder buff = null;
        for (Node node : element.content) {
            if (node instanceof TextNode textNode) {
                if (lastTextNode == null) {
                    lastTextNode = textNode;
                } else {
                    if (buff == null) {
                        buff = new StringBuilder(lastTextNode.getText());
                    }
                    buff.append(textNode.getText());
                }
            } else {
                if (lastTextNode != null) {
                    if (buff != null) {
                        writeString(buff.toString());
                        buff = null;
                    } else {
                        writeString(lastTextNode.getText());
                    }
                    lastTextNode = null;
                }
                writeNode(node);
            }
        }
        if (lastTextNode != null) {
            if (buff != null) {
                writeString(buff.toString());
            } else {
                writeString(lastTextNode.getText());
            }
        }
    }

    private void writeAttributes(ElementNode element) throws IOException {
        List<Attribute> attributes = element.getAttributes();
        if (attributes.isEmpty()) {
            return;
        }
        attributes.sort(TYPE_FIRST);
        for (Attribute attribute : attributes) {
            Namespace namespace = attribute.getNamespace();
            if (namespace != Namespace.NO_NAMESPACE && namespace != Namespace.XML_NAMESPACE) {
                String prefix = namespace.getPrefix();
                String uri = namespaceStack.getURI(prefix);
                if (!namespace.getURI().equals(uri)) {
                    writeNamespace(namespace);
                    namespaceStack.push(namespace);
                }
            }
            String attributeName = attribute.getName();
            if (attributeName.startsWith("xmlns:")) {
                String prefix = attributeName.substring(6);
                if (namespaceStack.getNamespaceForPrefix(prefix) == null) {
                    String uri = attribute.getValue();
                    namespaceStack.push(prefix, uri);
                    writeNamespace(prefix, uri);
                }
            } else if (attributeName.equals("xmlns")) {
                if (namespaceStack.getDefaultNamespace() == null) {
                    String uri = attribute.getValue();
                    namespaceStack.push(null, uri);
                    writeNamespace("", uri);
                }
            } else {
                writeAttribute(attribute.getQualifiedName(), attribute.getValue());
            }
        }
    }

    private void writeAttribute(String qualifiedName, String value) throws IOException {
        writer.write(" ");
        writer.write(qualifiedName);
        writer.write("=\"");
        writer.write(XmlEscaper.escapeAttribute(value));
        writer.write("\"");
        textLast = false;
    }

    private void writeNamespace(Namespace namespace) throws IOException {
        writeNamespace(namespace.getPrefix(), namespace.getURI());
    }

    private void writeNamespace(String prefix, String uri) throws IOException {
        if (prefix != null && !prefix.isEmpty()) {
            writer.write(" xmlns:");
            writer.write(prefix);
            writer.write("=\"");
        } else {
            writer.write(" xmlns=\"");
        }
        writer.write(uri);
        writer.write("\"");
    }

    private void writeString(String text) throws IOException {
        if (text == null || text.isEmpty()) {
            return;
        }
        String escaped = XmlEscaper.escapeText(text);
        if (trimText) {
            boolean first = true;
            StringTokenizer tokenizer = new StringTokenizer(escaped);
            while (tokenizer.hasMoreTokens()) {
                String token = tokenizer.nextToken();
                if (first) {
                    first = false;
                    if (textLast) {
                        writer.write(" ");
                    }
                } else {
                    writer.write(" ");
                }
                writer.write(token);
                textLast = true;
            }
        } else {
            textLast = true;
            writer.write(escaped);
        }
    }

    private void writeNodeText(TextNode node) throws IOException {
        String text = node.getText();
        if (text != null && !text.isEmpty()) {
            writer.write(XmlEscaper.escapeText(text));
            textLast = true;
        }
    }

    private void writeCDATA(String text) throws IOException {
        writer.write("<![CDATA[");
        if (text != null) {
            writer.write(text);
        }
        writer.write("]]>");
        textLast = false;
    }

    private void writeComment(String text) throws IOException {
        writePrintln();
        indent();
        writer.write("<!--");
        writer.write(text);
        writer.write("-->");
        textLast = false;
    }

    private void writeInstruction(InstructionNode instruction) throws IOException {
        writer.write("<?");
        writer.write(instruction.getTarget());
        writer.write(" ");
        writer.write(instruction.getData());
        writer.write("?>");
        writePrintln();
        textLast = false;
    }

    private boolean isElementSpacePreserved(ElementNode element) {
        Attribute attribute = element.findAttribute("space");
        if (attribute == null) {
            return preserve;
        }
        return "xml".equals(attribute.getNamespacePrefix()) && "preserve".equals(attribute.getValue());
    }

    private boolean isNamespaceDeclaration(Namespace namespace) {
        return namespace != null && namespace != Namespace.XML_NAMESPACE
                && namespace.getURI() != null && !namespaceStack.contains(namespace);
    }

    private void indent() throws IOException {
        for (int i = 0; i < indentLevel; i++) {
            writer.write(INDENT);
        }
    }

    private void writePrintln() throws IOException {
        writer.write(LINE_SEPARATOR);
    }
}
