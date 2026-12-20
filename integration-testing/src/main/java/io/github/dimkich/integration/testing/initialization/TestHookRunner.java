package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.BeanMethodInvoker;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.RequiredArgsConstructor;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * Executes declarative {@code <before>} and {@code <after>} hooks of test elements.
 * <p>
 * The runner keeps state only between entering a test element and leaving it. One-time hooks
 * without {@code applyTo} are accumulated for newly entered elements and executed on the first
 * executable leaf at the bean initialization stage (after the leaf state initializations). Rules
 * with {@code applyTo} stay active for the whole subtree of the declaring element and run on
 * matching leaves or on exit of matching nodes.
 * <p>
 * The before phase runs inside {@link StubAnswer#enable}, the after phase runs outside it and
 * reports every failure to the shared {@link Failure}, so one failed hook does not interrupt the
 * remaining hooks or test cleanup. When the root element is left, every queue and stack is cleared.
 */
@RequiredArgsConstructor
public class TestHookRunner implements InitializationStep {
    private final BeanMethodInvoker beanMethodInvoker;

    private final List<Test> pendingBeforeOwners = new ArrayList<>();
    private final Deque<Test> activeTests = new ArrayDeque<>();
    private boolean testCaseEntered;

    /**
     * Order of the before phase among initialization steps: after state initializations
     * (storage setup and loads, date/time, locale, bean properties) and before
     * {@code OnTableChangeInit}.
     *
     * @return the order value {@code 10000}
     */
    @Override
    public int getOrder() {
        return 10000;
    }

    /**
     * Executes the before hooks of a test element. Newly entered elements with one-time hooks are
     * accumulated and executed on the first executable leaf; the whole phase runs with stub
     * interception enabled.
     *
     * @param leaf test element being entered
     */
    @Override
    public void before(Test leaf) {
        if (leaf.hasOneTimeBefore()) {
            pendingBeforeOwners.add(leaf);
        }
        activeTests.addLast(leaf);
        if (leaf.matchesScope(Test.Scope.TestCase)) {
            testCaseEntered = true;
        }
        if (leaf.isContainer()) {
            return;
        }
        TestTimings.measure("case.before.hooks", () -> {
            List<Test> onceOwners = new ArrayList<>(pendingBeforeOwners);
            pendingBeforeOwners.clear();
            boolean enteredTestCase = testCaseEntered;
            testCaseEntered = false;
            StubAnswer.enable(() -> {
                for (Test owner : onceOwners) {
                    owner.invokeOwnBefore(beanMethodInvoker);
                }
                invokeScopedBefore(leaf, enteredTestCase);
            });
        });
    }

    private void invokeScopedBefore(Test leaf, boolean enteredTestCase) throws InvocationTargetException {
        for (Test.Scope scope : leaf.getBeforeHookScopes(enteredTestCase)) {
            for (Test owner : activeTests) {
                owner.invokeScopedBefore(scope, beanMethodInvoker);
            }
        }
    }

    /**
     * Executes the after hooks of a test element being left. Own hooks without {@code applyTo}
     * run first, then active {@code applyTo} rules matching this element in reverse scope order
     * and from the innermost node to the outermost one. Every hook is reported to the given
     * failure collector, so all hooks and subsequent cleanup steps still run.
     *
     * @param test     test element being left
     * @param failures shared failure collector of the after phase
     */
    @Override
    public void after(Test test, Failure failures) {
        if (!activeTests.contains(test)) {
            activeTests.addLast(test);
        }
        TestTimings.measure("case.after.hooks", () -> {
            try {
                test.invokeOwnAfter(beanMethodInvoker, failures);
                invokeScopedAfter(test, failures);
            } finally {
                activeTests.removeLastOccurrence(test);
                pendingBeforeOwners.clear();
                testCaseEntered = false;
                if (test.getParentTest() == null) {
                    activeTests.clear();
                }
            }
        });
    }

    private void invokeScopedAfter(Test test, Failure failures) {
        for (Test.Scope scope : test.getAfterHookScopes()) {
            for (Iterator<Test> iterator = activeTests.descendingIterator(); iterator.hasNext(); ) {
                iterator.next().invokeScopedAfter(scope, beanMethodInvoker, failures);
            }
        }
    }
}
