package io.github.dimkich.integration.testing.format.xml.version;

import io.github.dimkich.integration.testing.format.xml.tnode.TNode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class V04MigrationTest {
    private final V0_4Migration migration = new V0_4Migration();

    @Test
    void renamesTablesToChange() {
        TNode root = create("<test><init type=\"SqlStorageInit\">"
                + "<tablesToChange>t1,t2</tablesToChange>"
                + "</init></test>");

        assertTrue(migration.migrate(root));
        assertEquals(List.of("t1,t2"), values(root, "tablesToClear"));
        assertEquals(List.of(), values(root, "tablesToChange"));
        assertFalse(migration.migrate(root));
    }

    @Test
    void renamesMockInvokeToStubCall() {
        TNode root = create("<test>"
                + "<mockInvoke name=\"a\" method=\"m1\"/>"
                + "<test type=\"Case\"><mockInvoke name=\"b\" method=\"m2\"/></test>"
                + "</test>");

        assertTrue(migration.migrate(root));
        assertEquals(List.of("a", "b"), attributeValues(root, "stubCall", "name"));
        assertEquals(List.of(), root.findNodes("mockInvoke").toList());
        assertFalse(migration.migrate(root));
    }

    @Test
    void removesLegacyStubInit() {
        TNode root = create("<test>"
                + "<init type=\"mockInit\" resetAll=\"true\"/>"
                + "<init type=\"MockInit\"/>"
                + "<init type=\"StubInit\"/>"
                + "<init type=\"DateTimeInit\" dateTime=\"2025-01-01T00:00:00Z\"/>"
                + "</test>");

        assertTrue(migration.migrate(root));
        assertEquals(List.of("DateTimeInit"), attributeValues(root, "init", "type"));
        assertFalse(migration.migrate(root));
    }

    @Test
    void mergesTablesToChangeAndTablesToClear() {
        TNode root = create("<test><init type=\"SqlStorageInit\">"
                + "<tablesToChange>t2, t3</tablesToChange>"
                + "<tablesToClear>t1,t2</tablesToClear>"
                + "</init></test>");

        assertTrue(migration.migrate(root));
        assertEquals(List.of("t1,t2,t3"), values(root, "tablesToClear"));
        assertEquals(List.of(), values(root, "tablesToChange"));
        assertFalse(migration.migrate(root));
    }

    private static TNode create(String xml) {
        return TNode.create(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static List<String> values(TNode root, String name) {
        return root.findNodes(name).map(TNode::getValue).toList();
    }

    private static List<String> attributeValues(TNode root, String name, String attribute) {
        return root.findNodes(name).map(node -> node.getAttributeValue(attribute)).toList();
    }
}
