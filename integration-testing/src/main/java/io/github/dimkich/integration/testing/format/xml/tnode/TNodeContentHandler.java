package io.github.dimkich.integration.testing.format.xml.tnode;

import org.xml.sax.Attributes;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.helpers.DefaultHandler;

import java.util.ArrayDeque;
import java.util.Deque;

class TNodeContentHandler extends DefaultHandler implements LexicalHandler {
    private final Deque<ElementNode> elementStack = new ArrayDeque<>();
    private final NamespaceStack namespaceStack = new NamespaceStack();
    private DocumentNode document;
    private ElementNode currentElement;
    private ElementNode startElement;
    private Locator locator;
    private String currentLocation;
    private int declaredNamespaceIndex;
    private boolean insideCDATASection;
    private StringBuilder cdataText;

    @Override
    public void setDocumentLocator(Locator locator) {
        this.locator = locator;
    }

    DocumentNode getDocument() {
        return document;
    }

    /**
     * Default method of {@link org.xml.sax.ContentHandler} since Java 21, called by Xerces by name.
     */
    public void declaration(String version, String encoding, String standalone) {
        String declaration = "<?xml "
                + (version != null ? "version='" + version + "'" : "")
                + (encoding != null ? " encoding='" + encoding + "'" : "")
                + (standalone != null ? " standalone='" + standalone + "'" : "")
                + "?>";
        document.setDeclaration(declaration);
    }

    @Override
    public void startDocument() {
        document = new DocumentNode();
        currentElement = null;
        elementStack.clear();
        namespaceStack.clear();
        declaredNamespaceIndex = 0;
    }

    @Override
    public void startPrefixMapping(String prefix, String uri) {
        namespaceStack.push(prefix, uri);
    }

    @Override
    public void endPrefixMapping(String prefix) {
        namespaceStack.pop(prefix);
        declaredNamespaceIndex = namespaceStack.size();
    }

    @Override
    public void startElement(String namespaceURI, String localName, String qualifiedName, Attributes attributes) {
        ElementNode element = createElement(namespaceURI, localName, qualifiedName);
        if (currentElement == null) {
            document.append(element);
        } else {
            currentElement.append(element);
        }
        addDeclaredNamespaces(element);
        addAttributes(element, attributes);
        elementStack.push(element);
        currentElement = element;
        startElement = element;
        currentLocation = currentLocation();
    }

    @Override
    public void endElement(String namespaceURI, String localName, String qualifiedName) {
        ElementNode endElement = currentElement;
        elementStack.pop();
        currentElement = elementStack.peek();
        String location = currentLocation();
        if (startElement == endElement && !currentLocation.equals(location) && endElement.content.isEmpty()) {
            endElement.setText("");
        }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
        if (length <= 0 || currentElement == null) {
            return;
        }
        String text = new String(ch, start, length);
        if (insideCDATASection) {
            cdataText.append(text);
        } else {
            currentElement.addText(text);
        }
    }

    @Override
    public void comment(char[] ch, int start, int length) {
        String text = new String(ch, start, length);
        if (currentElement == null) {
            document.append(new CommentNode(text));
        } else {
            currentElement.addComment(text);
        }
    }

    @Override
    public void processingInstruction(String target, String data) {
        if (currentElement == null) {
            document.append(new InstructionNode(target, data));
        } else {
            currentElement.addInstruction(target, data);
        }
    }

    @Override
    public void startCDATA() {
        insideCDATASection = true;
        cdataText = new StringBuilder();
    }

    @Override
    public void endCDATA() {
        insideCDATASection = false;
        currentElement.addCData(cdataText.toString());
    }

    @Override
    public void startDTD(String name, String publicId, String systemId) {
    }

    @Override
    public void endDTD() {
    }

    @Override
    public void startEntity(String name) {
    }

    @Override
    public void endEntity(String name) {
    }

    @Override
    public void error(SAXParseException exception) throws SAXException {
        throw exception;
    }

    private ElementNode createElement(String namespaceURI, String localName, String qualifiedName) {
        String prefix = "";
        int index = qualifiedName.indexOf(':');
        if (index > 0) {
            prefix = qualifiedName.substring(0, index);
        }
        Namespace namespace = Namespace.get(prefix, namespaceURI);
        return new ElementNode(new QName(localName, namespace));
    }

    private void addDeclaredNamespaces(ElementNode element) {
        for (int size = namespaceStack.size(); declaredNamespaceIndex < size; declaredNamespaceIndex++) {
            Namespace namespace = namespaceStack.getNamespace(declaredNamespaceIndex);
            element.append(new NamespaceNode(namespace));
        }
    }

    private void addAttributes(ElementNode element, Attributes attributes) {
        for (int i = 0; i < attributes.getLength(); i++) {
            String qualifiedName = attributes.getQName(i);
            if (qualifiedName.startsWith("xmlns")) {
                continue;
            }
            String namespaceURI = attributes.getURI(i);
            String localName = attributes.getLocalName(i);
            Namespace namespace = Namespace.NO_NAMESPACE;
            int index = qualifiedName.indexOf(':');
            if (index > 0) {
                namespace = Namespace.get(qualifiedName.substring(0, index), namespaceURI);
                if (localName.trim().isEmpty()) {
                    localName = qualifiedName.substring(index + 1);
                }
            } else if (localName.trim().isEmpty()) {
                localName = qualifiedName;
            }
            element.getAttributes().add(new Attribute(new QName(localName, namespace), attributes.getValue(i)));
        }
    }

    private String currentLocation() {
        return locator.getPublicId() + ":" + locator.getSystemId() + ":" + locator.getLineNumber() + ":"
                + locator.getColumnNumber();
    }
}
