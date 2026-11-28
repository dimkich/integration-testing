package io.github.dimkich.integration.testing.format.xml.version;

import io.github.dimkich.integration.testing.format.xml.tnode.TNode;
import io.github.dimkich.integration.testing.util.TestUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Migrates XML test files to the unified bean method call format:
 * <ul>
 *   <li>test arguments {@code <request>} become {@code <arg>};</li>
 *   <li>test result {@code <response>} becomes {@code <result>};</li>
 *   <li>{@code BeanInit} elements {@code <bean name="..." method="..."/>} become
 *       {@code <call bean="..." method="..."/>};</li>
 *   <li>{@code OnTableChangeInit} attributes {@code beanName}/{@code beanMethod} become
 *       {@code bean}/{@code method}; the attributes are written in the canonical order
 *       {@code tableName}, {@code bean}, {@code method}.</li>
 * </ul>
 * The migration only touches direct children of test elements, so HTTP responses of
 * {@code webStubCall} are left intact.
 */
public class V0_4MethodCallMigration implements XmlMigration {
    private static final String TEST_ELEMENT = "test";
    private static final String INIT_ELEMENT = "init";
    private static final String BEAN_ELEMENT = "bean";
    private static final String CALL_ELEMENT = "call";
    private static final String REQUEST_ELEMENT = "request";
    private static final String ARG_ELEMENT = "arg";
    private static final String RESPONSE_ELEMENT = "response";
    private static final String RESULT_ELEMENT = "result";
    private static final String ON_TABLE_CHANGE_ELEMENT = "onTableChange";
    private static final String BEAN_INIT_TYPE = "BeanInit";
    private static final String TYPE_ATTRIBUTE = "type";
    private static final String NAME_ATTRIBUTE = "name";
    private static final String BEAN_ATTRIBUTE = "bean";
    private static final String METHOD_ATTRIBUTE = "method";
    private static final String BEAN_NAME_ATTRIBUTE = "beanName";
    private static final String BEAN_METHOD_ATTRIBUTE = "beanMethod";
    private static final String TABLE_NAME_ATTRIBUTE = "tableName";
    private static final List<String> ON_TABLE_CHANGE_ATTRIBUTE_ORDER =
            List.of(TABLE_NAME_ATTRIBUTE, BEAN_ATTRIBUTE, METHOD_ATTRIBUTE);

    @Override
    public void migrate(String path) {
        migrate(TestUtils.getTestResourceFile(path));
    }

    /**
     * Migrates a single file or every XML file in a directory.
     *
     * @param file file or directory to migrate
     */
    public void migrate(File file) {
        if (file.isDirectory()) {
            try (Stream<Path> paths = Files.walk(file.toPath())) {
                paths.filter(path -> path.toString().endsWith(".xml"))
                        .map(Path::toFile)
                        .forEach(this::migrateFile);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to walk directory " + file.getAbsolutePath(), e);
            }
            return;
        }
        migrateFile(file);
    }

    /**
     * Applies the migration to the given document root.
     *
     * @param root the root node of the XML test document
     * @return {@code true} if the document was changed and has to be saved
     */
    public boolean migrate(TNode root) {
        boolean changed = migrateTests(root);
        changed |= migrateBeanInits(root);
        changed |= migrateOnTableChange(root);
        return changed;
    }

    private void migrateFile(File file) {
        TNode node = TNode.create(file);
        if (!isTestFile(node)) {
            return;
        }
        if (migrate(node)) {
            node.save(file);
        }
    }

    private boolean isTestFile(TNode root) {
        return root.getChildNodes()
                .findFirst()
                .map(TNode::getName)
                .filter(TEST_ELEMENT::equals)
                .isPresent();
    }

    private boolean migrateTests(TNode root) {
        boolean changed = false;
        for (TNode test : root.findNodes(TEST_ELEMENT).toList()) {
            changed |= renameChildren(test, REQUEST_ELEMENT, ARG_ELEMENT);
            changed |= renameChildren(test, RESPONSE_ELEMENT, RESULT_ELEMENT);
        }
        return changed;
    }

    private boolean migrateBeanInits(TNode root) {
        boolean changed = false;
        for (TNode init : root.findNodes(INIT_ELEMENT).toList()) {
            if (!BEAN_INIT_TYPE.equalsIgnoreCase(init.getAttributeValue(TYPE_ATTRIBUTE))) {
                continue;
            }
            for (TNode bean : init.findChildNodes(BEAN_ELEMENT).toList()) {
                String name = bean.getAttributeValue(NAME_ATTRIBUTE);
                bean.setName(CALL_ELEMENT);
                if (name != null) {
                    bean.removeAttribute(NAME_ATTRIBUTE);
                    bean.setAttributeValue(BEAN_ATTRIBUTE, name);
                }
                changed = true;
            }
            changed |= renameChildren(init, REQUEST_ELEMENT, ARG_ELEMENT);
        }
        return changed;
    }

    private boolean migrateOnTableChange(TNode root) {
        boolean changed = false;
        for (TNode action : root.findNodes(ON_TABLE_CHANGE_ELEMENT).toList()) {
            changed |= renameAttribute(action, BEAN_NAME_ATTRIBUTE, BEAN_ATTRIBUTE);
            changed |= renameAttribute(action, BEAN_METHOD_ATTRIBUTE, METHOD_ATTRIBUTE);
            changed |= renameChildren(action, REQUEST_ELEMENT, ARG_ELEMENT);
            changed |= normalizeAttributeOrder(action, ON_TABLE_CHANGE_ATTRIBUTE_ORDER);
        }
        return changed;
    }

    /**
     * Moves the listed attributes to the front of the attribute list, preserving the order of the
     * remaining attributes.
     *
     * @param node           node whose attributes are reordered
     * @param attributeOrder attributes that have to go first, in the given order
     * @return {@code true} if the attribute order changed
     */
    private boolean normalizeAttributeOrder(TNode node, List<String> attributeOrder) {
        Map<String, String> attributes = node.getAttributes();
        List<String> desiredOrder = new ArrayList<>();
        for (String name : attributeOrder) {
            if (attributes.containsKey(name)) {
                desiredOrder.add(name);
            }
        }
        for (String name : attributes.keySet()) {
            if (!desiredOrder.contains(name)) {
                desiredOrder.add(name);
            }
        }
        if (desiredOrder.equals(new ArrayList<>(attributes.keySet()))) {
            return false;
        }
        for (String name : attributes.keySet()) {
            node.removeAttribute(name);
        }
        for (String name : desiredOrder) {
            node.setAttributeValue(name, attributes.get(name));
        }
        return true;
    }

    private boolean renameAttribute(TNode node, String oldName, String newName) {
        String value = node.getAttributeValue(oldName);
        if (value == null) {
            return false;
        }
        node.removeAttribute(oldName);
        node.setAttributeValue(newName, value);
        return true;
    }

    private boolean renameChildren(TNode parent, String oldName, String newName) {
        boolean changed = false;
        List<TNode> children = parent.findChildNodes(oldName).toList();
        for (TNode child : children) {
            child.setName(newName);
            changed = true;
        }
        return changed;
    }

    public static void main(String[] args) {
        V0_4MethodCallMigration migration = new V0_4MethodCallMigration();
        for (String path : args) {
            migration.migrate(new File(path));
        }
    }
}
