package io.github.dimkich.integration.testing.execution;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.util.Failure;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
@Service
@RequiredArgsConstructor
public class TestHookRunner {
    /**
     * Order of the before phase among initialization setups. It runs after state initializations
     * (storage setup and loads, date/time, locale, bean properties) and before
     * {@code OnTableChangeInit}.
     */
    public static final int ORDER = 10000;

    private final BeanMethodInvoker beanMethodInvoker;

    private final List<Test> pendingBeforeOwners = new ArrayList<>();
    private final Deque<Test> activeTests = new ArrayDeque<>();
    private boolean testCaseEntered;

    /**
     * Registers hooks declared on a newly entered test element.
     *
     * @param test test element being entered
     */
    public void enter(Test test) {
        if (test.hasOneTimeBefore()) {
            pendingBeforeOwners.add(test);
        }
        activeTests.addLast(test);
        if (test.matchesScope(Test.Scope.TestCase)) {
            testCaseEntered = true;
        }
    }

    /**
     * Executes the before hooks of an executable leaf. One-time hooks are detached from pending
     * tracking before execution, so a failure neither loses nor repeats them. The whole phase runs
     * with stub interception enabled.
     *
     * @param leaf executable leaf being entered
     * @throws Exception if a hook cannot be invoked or the invoked method fails
     */
    public void before(Test leaf) throws Exception {
        if (leaf.isContainer()) {
            return;
        }
        long timingStart = TestTimings.start();
        try {
            List<Test> onceOwners = new ArrayList<>(pendingBeforeOwners);
            pendingBeforeOwners.clear();
            boolean enteredTestCase = testCaseEntered;
            testCaseEntered = false;
            StubAnswer.enable(() -> {
                for (Test owner : onceOwners) {
                    owner.invokeOwnBefore(beanMethodInvoker);
                }
                for (Test.Scope scope : leaf.getBeforeHookScopes(enteredTestCase)) {
                    for (Test owner : activeTests) {
                        owner.invokeScopedBefore(scope, beanMethodInvoker);
                    }
                }
            });
        } finally {
            TestTimings.stop("case.before.hooks", timingStart);
        }
    }

    /**
     * Drops pending one-time hooks when the before phase was not reached because an earlier
     * initialization failed. The hooks must not leak into the next leaf or test case.
     *
     * @param test test element whose before phase failed
     */
    public void beforeFailed(Test test) {
        pendingBeforeOwners.clear();
        testCaseEntered = false;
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
    public void after(Test test, Failure failures) {
        long timingStart = TestTimings.start();
        try {
            test.invokeOwnAfter(beanMethodInvoker, failures);
            for (Test.Scope scope : test.getAfterHookScopes()) {
                for (Iterator<Test> iterator = activeTests.descendingIterator(); iterator.hasNext(); ) {
                    iterator.next().invokeScopedAfter(scope, beanMethodInvoker, failures);
                }
            }
        } finally {
            activeTests.removeLastOccurrence(test);
            pendingBeforeOwners.remove(test);
            if (test.getParentTest() == null) {
                pendingBeforeOwners.clear();
                activeTests.clear();
                testCaseEntered = false;
            }
            TestTimings.stop("case.after.hooks", timingStart);
        }
    }
}
