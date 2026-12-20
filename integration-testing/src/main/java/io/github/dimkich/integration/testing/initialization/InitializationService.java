package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.ListIterator;

@RequiredArgsConstructor
public class InitializationService {
    private final List<InitSetup<? extends TestInit, ? extends TestInitState<?>>> initSetups;
    private final List<InitializationStep> steps;

    public void beforeTest(Test test) {
        if (test.getParentTest() == null) {
            for (InitSetup<?, ?> setup : initSetups) {
                setup.clear();
            }
        }
        for (InitSetup<?, ?> setup : initSetups) {
            setup.addInits(test);
        }
        for (InitializationStep step : steps) {
            step.before(test);
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends TestInitState<?>> T changeCurrentStatus(Class<? extends TestInit> testInitClass) {
        for (InitSetup<?, ?> setup : initSetups) {
            if (setup.getTestCaseInitClass() == testInitClass) {
                return (T) setup.changeCurrentStatus();
            }
        }
        return null;
    }

    /**
     * Removes the init state of the test. When the root test is left, every setup is applied once
     * more with its default state, so global changes do not leak outside the test tree.
     * Every step runs even when an earlier one fails.
     *
     * @param test     the test being left
     * @param failures shared failure collector of the after phase
     */
    public void afterTest(Test test, Failure failures) {
        ListIterator<InitializationStep> li = steps.listIterator(steps.size());
        while (li.hasPrevious()) {
            InitializationStep step = li.previous();
            failures.run(() -> step.after(test, failures));
        }
    }
}
