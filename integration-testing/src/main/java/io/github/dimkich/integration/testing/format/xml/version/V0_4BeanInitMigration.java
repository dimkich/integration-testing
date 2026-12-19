package io.github.dimkich.integration.testing.format.xml.version;

import io.github.dimkich.integration.testing.format.xml.tnode.TNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts legacy {@code <init type="BeanInit"><call .../></init>} declarations into declarative
 * {@code <before .../>} hooks.
 */
public class V0_4BeanInitMigration {
    private static final String TEST_ELEMENT = "test";
    private static final String INIT_ELEMENT = "init";
    private static final String CALL_ELEMENT = "call";
    private static final String BEAN_ELEMENT = "bean";
    private static final String BEFORE_ELEMENT = "before";
    private static final String BEAN_INIT_TYPE = "BeanInit";
    private static final String APPLY_TO_ATTRIBUTE = "applyTo";
    private static final String TYPE_ATTRIBUTE = "type";
    private static final String TEST_CONTAINER_TYPE = "Container";
    private static final String TEST_CONTAINER_SCOPE = "TestContainer";
    private static final String TEST_CASE_SCOPE = "TestCase";
    private static final String BEAN_ATTRIBUTE = "bean";
    private static final String NAME_ATTRIBUTE = "name";
    private static final String METHOD_ATTRIBUTE = "method";

    /**
     * Converts all legacy BeanInit declarations in the document.
     *
     * @param root root node of the test XML document
     * @return {@code true} if the document was changed
     */
    public boolean migrate(TNode root) {
        boolean changed = false;
        for (TNode test : root.findNodes(TEST_ELEMENT).toList()) {
            changed |= migrateTest(test);
        }
        return changed;
    }

    /**
     * Converts legacy BeanInit declarations among direct children of the given test element.
     *
     * @param test test element to migrate
     * @return {@code true} if the test element was changed
     */
    public boolean migrateTest(TNode test) {
        List<TNode> replacement = new ArrayList<>();
        boolean changed = false;
        for (TNode child : test.getChildNodes().toList()) {
            if (isBeanInit(child)) {
                replacement.addAll(toBeforeHooks(test, child));
                changed = true;
            } else {
                replacement.add(child);
            }
        }
        if (changed) {
            test.setChildNodes(replacement);
        }
        return changed;
    }

    /**
     * Checks whether the node is an {@code <init type="BeanInit">} element.
     *
     * @param node node to check
     * @return {@code true} for BeanInit declarations
     */
    public boolean isBeanInit(TNode node) {
        return INIT_ELEMENT.equals(node.getName())
                && BEAN_INIT_TYPE.equalsIgnoreCase(node.getAttributeValue(TYPE_ATTRIBUTE));
    }

    /**
     * Converts a BeanInit declaration into one before hook per method call.
     *
     * @param test declaring test element
     * @param init BeanInit declaration
     * @return created before hooks
     */
    public List<TNode> toBeforeHooks(TNode test, TNode init) {
        List<TNode> hooks = new ArrayList<>();
        String applyTo = resolveApplyTo(test, init);
        for (TNode call : init.getChildNodes().toList()) {
            if (CALL_ELEMENT.equals(call.getName()) || BEAN_ELEMENT.equals(call.getName())) {
                hooks.add(toBefore(test, call, applyTo));
            }
        }
        return hooks;
    }

    /**
     * Resolves the scope of the resulting hook. An init on a container becomes
     * {@code applyTo="TestCase"} because the old stateless init was applied to every test case;
     * explicit {@code TestContainer} becomes absent because hooks do not expand to containers.
     *
     * @param test declaring test element
     * @param init BeanInit declaration
     * @return scope attribute value, or {@code null}
     */
    public String resolveApplyTo(TNode test, TNode init) {
        String applyTo = init.getAttributeValue(APPLY_TO_ATTRIBUTE);
        if (applyTo == null && TEST_ELEMENT.equals(test.getName())
                && TEST_CONTAINER_TYPE.equalsIgnoreCase(test.getAttributeValue(TYPE_ATTRIBUTE))) {
            return TEST_CASE_SCOPE;
        }
        if (TEST_CONTAINER_SCOPE.equals(applyTo)) {
            return null;
        }
        return applyTo;
    }

    /**
     * Creates a before hook from a legacy method call.
     *
     * @param test    declaring test element used as the parent while building the node
     * @param call    legacy call element
     * @param applyTo resolved scope value, or {@code null}
     * @return created before hook node
     */
    public TNode toBefore(TNode test, TNode call, String applyTo) {
        TNode before = test.addChild(BEFORE_ELEMENT);
        if (applyTo != null) {
            before.setAttributeValue(APPLY_TO_ATTRIBUTE, applyTo);
        }
        String bean = call.getAttributeValue(BEAN_ATTRIBUTE);
        if (bean == null) {
            bean = call.getAttributeValue(NAME_ATTRIBUTE);
        }
        if (bean != null) {
            before.setAttributeValue(BEAN_ATTRIBUTE, bean);
        }
        String method = call.getAttributeValue(METHOD_ATTRIBUTE);
        if (method != null) {
            before.setAttributeValue(METHOD_ATTRIBUTE, method);
        }
        List<TNode> arguments = call.getChildNodes().toList();
        if (!arguments.isEmpty()) {
            before.setChildNodes(arguments);
        }
        return before;
    }
}
