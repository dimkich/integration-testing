package io.github.dimkich.integration.testing.format.xml.tnode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TNodeTest {
    private static final String ls = System.lineSeparator();

    static Object[][] findData() {
        return new Object[][]{
                {"<t/>", find(n -> n.findChildNode("t")), "\n<t/>"},
                {"<t/>", find(n -> n.getAttributeValue("a")), null},
                {"<t/>", find(n -> n.findChildNode("t").getAttributeValue("a")), null},
                {"<t>tx</t>", find(n -> n.findChildNode("t").getValue()), "tx"},
                {"<t a=\"1\"/>", find(n -> n.findChildNode("t").getAttributeValue("a")), "1"},
                {"<r><a><b/></a><b/><b/></r>", find(TNode::findNodes),
                        """

                                <r>
                                    <a>
                                        <b/>
                                    </a>
                                    <b/>
                                    <b/>
                                </r>;
                                <a>
                                    <b/>
                                </a>;
                                <b/>;
                                <b/>;
                                <b/>"""},
                {"<r><a><b/></a><b/><b/></r>", find(n -> n.findNodes("b")), "\n<b/>;\n<b/>;\n<b/>"},
                {"<r><a><b/></a><b/><b/></r>", find(n -> n.findChildNode("r").findChildNode("b")),
                        "\n<b/>"},
                {"<r><a><b/></a><b/><b/></r>", find(n -> n.findChildNode("r").findChildNodes("b")),
                        "\n<b/>;\n<b/>"},
        };
    }

    @ParameterizedTest
    @MethodSource("findData")
    void find(String xml, Function<TNode, Object> function, String expected) {
        TNode root = create(xml);
        Object result = function.apply(root);
        if (result instanceof TNode node) {
            result = toString(node);
        } else if (result instanceof Stream<?> stream) {
            result = stream.map(n -> (TNode) n).map(this::toString).collect(Collectors.joining(";"));
        }
        assertEquals(expected == null ? null : expected.replace("\n", ls),
                result != null ? result.toString() : null);
    }

    static Object[][] changeData() {
        return new Object[][]{
                {"<t/>", set(n -> fc(n).setAttributeValue("a", "1")), "<t a=\"1\"/>"},
                {"<t/>", set(n -> fc(n).setAttributeValue("a", "<x>]]>>\001")), "<t a=\"&lt;x>]]>>&#x1;\"/>"},
                {"<t/>", set(n -> fc(n).addNamespace("xsi","http://www.w3.org/2001/XMLSchema-instance")
                        .setAttributeValue("xsi:nil", "true")),
                        "<t xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:nil=\"true\"/>"},
                {"<t a=\"1\"/>", set(n -> fc(n).setAttributeValue("a", null)), "<t/>"},
                {"<t/>", set(n -> fc(n).setValue("text")), "<t>text</t>"},
                {"<t/>", set(n -> fc(n).setValue("<x>]]>>\001")), "<t>&lt;x>]]&gt;>&#x1;</t>"},
                {"<t><a/>text<b/></t>", set(n -> fc(n).setValue(null)), "<t>\n    <a/>\n    <b/>\n</t>"},
                {"<t><a/><b/></t>", set(n -> fc(n).findChildNode("b").remove()), "<t>\n    <a/>\n</t>"},
                {"<t/>", set(n -> fc(n).addChild("w")), "<t>\n    <w/>\n</t>"},
                {"<t/>", set(n -> fc(n).addChild("w", "tx")), "<t>\n    <w>tx</w>\n</t>"},
                {"<t a1=\"e\"/>", set(n -> fc(n).setName("w")), "<w a1=\"e\"/>"},
                {"<t/>", set(n -> fc(n).setChildNodes(fc(create("<x><a/><b/><c/></x>")).getChildNodes().toList())),
                        "<t>\n    <a/>\n    <b/>\n    <c/>\n</t>"},
        };
    }

    @ParameterizedTest
    @MethodSource("changeData")
    void change(String xml, Consumer<TNode> consumer, String expected) {
        TNode root = create(xml);
        consumer.accept(root);
        assertEquals(
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + expected.replace("\n", ls) + ls,
                toString(root)
        );
    }

    @ParameterizedTest
    @MethodSource("declarationData")
    void keepsDeclaration(String xml, String expected) {
        TNode root = create(xml);
        assertEquals(expected.replace("\n", ls), toString(root));
    }

    static Object[][] declarationData() {
        return new Object[][]{
                {"<?xml version='1.1' encoding='UTF-8'?><t/>",
                        "<?xml version='1.1' encoding='UTF-8'?>\n<t/>\n"},
                {"<?xml version=\"1.0\" encoding=\"UTF-8\"?><t/>",
                        "<?xml version='1.0' encoding='UTF-8'?>\n<t/>\n"},
                {"<?xml version='1.0' encoding='windows-1251'?><t/>",
                        "<?xml version='1.0' encoding='windows-1251'?>\n<t/>\n"},
                {"<t/>", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<t/>\n"},
        };
    }

    @Test
    void declarationOfPreviousDocumentIsNotReused() {
        create("<?xml version='1.1' encoding='UTF-8'?><t/>");
        TNode undeclared = create("<t/>");
        ByteArrayOutputStream stream = new ByteArrayOutputStream();

        undeclared.save(stream);

        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + "<t/>" + ls, stream.toString());
    }

    @Test
    void savesCommentsAndKeepsAttributeOrder() {
        TNode root = create("<!-- top --><t b=\"2\" type=\"Type\" a=\"1\"/>");
        ByteArrayOutputStream stream = new ByteArrayOutputStream();

        root.save(stream);

        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + "<!-- top -->" + ls
                + "<t type=\"Type\" b=\"2\" a=\"1\"/>" + ls, stream.toString());
    }

    @ParameterizedTest
    @MethodSource("layoutData")
    void preservesLayout(String xml, String expected) {
        TNode root = create(xml);
        assertEquals(
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + expected.replace("\n", ls) + ls,
                toString(root)
        );
    }

    static Object[][] layoutData() {
        return new Object[][]{
                {"<t><![CDATA[<x>&y]]></t>", "<t><![CDATA[<x>&y]]></t>"},
                {"<x:root xmlns:x=\"urn:x\"><x:a x:k=\"v\"/></x:root>",
                        "<x:root xmlns:x=\"urn:x\">\n    <x:a x:k=\"v\"/>\n</x:root>"},
                {"<root xmlns=\"urn:x\"><a/></root>",
                        "<root xmlns=\"urn:x\">\n    <a/>\n</root>"},
                {"<a xmlns:p=\"urn:x\"><b xmlns:p=\"urn:x\"/></a>",
                        "<a xmlns:p=\"urn:x\">\n    <b></b>\n</a>"},
                {"<t xml:space=\"preserve\">  a  b  </t>", "<t xml:space=\"preserve\">  a  b  </t>"},
                {"<t><a/>  <!-- c -->  <b/></t>", "<t>\n    <a/>\n    <!-- c -->\n    <b/>\n</t>"},
                {"<t>&#x7f; tail ></t>", "<t>&#x7f; tail ></t>"},
                {"<t><a></a><b/></t>", "<t>\n    <a></a>\n    <b/>\n</t>"},
        };
    }

    @Test
    void keepsProcessingInstruction() {
        TNode root = create("<?pi data?><t/>");
        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?><?pi data?>" + ls + ls + "<t/>" + ls,
                toString(root));
    }

    @Test
    void readsPrefixedAttributeByLocalName() {
        TNode node = fc(create("<t xmlns:xsi=\"urn:xsi\" xsi:nil=\"true\"/>"));

        assertEquals("true", node.getAttributeValue("nil"));
        assertEquals(Map.of("nil", "true"), node.getAttributes());

        node.removeAttribute("nil");

        assertNull(node.getAttributeValue("nil"));
        assertEquals(Map.of(), node.getAttributes());
    }

    @Test
    void addChildResolvesDeclaredPrefix() {
        TNode root = create("<t xmlns:x=\"urn:x\"/>");

        TNode child = fc(root).addChild("x:z");

        assertEquals("z", child.getName());
        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + "<t xmlns:x=\"urn:x\">" + ls
                + "    <x:z/>" + ls + "</t>" + ls, toString(root));
    }

    @Test
    void addChildRejectsUnknownPrefix() {
        TNode root = create("<t/>");

        assertThrows(IllegalArgumentException.class, () -> fc(root).addChild("y:z"));
    }

    @Test
    void setChildNodesKeepsSourceChildren() {
        TNode root = create("<t/>");
        TNode source = create("<x><a/><b/></x>");

        fc(root).setChildNodes(fc(source).getChildNodes().toList());

        assertEquals(2, fc(source).getChildNodes().count());
        assertEquals(2, fc(root).getChildNodes().count());
    }

    @Test
    void rejectsMalformedXml() {
        assertThrows(Exception.class, () -> create("<t>"));
    }

    @Test
    void savesAndReadsFile(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("test.xml");
        Files.writeString(file, "<t><a/></t>");
        TNode root = TNode.create(file.toFile());

        fc(root).addChild("b");
        root.save(file.toFile());

        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ls + "<t>" + ls + "    <a/>" + ls
                + "    <b/>" + ls + "</t>" + ls, Files.readString(file));
    }

    @Test
    void rejectsExternalEntity(@TempDir Path dir) throws Exception {
        Path secret = dir.resolve("secret.txt");
        Files.writeString(secret, "secret-content");
        String xml = "<!DOCTYPE t [<!ENTITY xxe SYSTEM \"" + secret.toUri() + "\">]><t>&xxe;</t>";

        assertThrows(Exception.class, () -> TNode.create(new ByteArrayInputStream(xml.getBytes())));
    }

    @Test
    void rejectsInternalEntityExpansion() {
        String xml = "<!DOCTYPE t [<!ENTITY xxe \"expanded\">]><t>&xxe;</t>";

        assertThrows(Exception.class, () -> TNode.create(new ByteArrayInputStream(xml.getBytes())));
    }

    private static TNode fc(TNode node) {
        return node.getChildNodes().findFirst().orElseThrow(() -> new RuntimeException("No child node found"));
    }

    private static Function<TNode, Object> find(Function<TNode, Object> function) {
        return function;
    }

    private static Consumer<TNode> set(Consumer<TNode> consumer) {
        return consumer;
    }

    private static TNode create(String text) {
        return TNode.create(new ByteArrayInputStream(text.getBytes()));
    }

    private String toString(TNode node) {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        node.save(stream);
        return stream.toString();
    }
}