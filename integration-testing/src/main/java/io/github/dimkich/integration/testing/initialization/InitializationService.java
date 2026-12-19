package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.util.Failure;
import io.github.dimkich.integration.testing.util.TestTimings;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InitializationService {
    private final Map<Class<? extends TestInit>, InitStateBuilder<TestInit, ?>> inits;

    @SuppressWarnings("unchecked")
    public InitializationService(List<InitSetup<? extends TestInit,
            ? extends TestInitState<?>>> initSetups) {
        this.inits = initSetups.stream()
                .sorted()
                .collect(Collectors.toMap(InitSetup::getTestCaseInitClass,
                        is -> new InitStateBuilder<>((InitSetup<TestInit, ?>) is),
                        (v1, v2) -> v2, LinkedHashMap::new));
    }

    public void beforeTest(Test test) throws Exception {
        if (test.getParentTest() == null) {
            for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
                builder.clear();
            }
        }
        // Inits expanded through level cursors must be pushed before the cursors are read:
        // otherwise the declaring element would not see its own init.
        for (TestInit init : test.getInits()) {
            InitStateBuilder<TestInit, ?> builder = inits.get(init.getClass());
            if (builder.isCursorRouted(init)) {
                builder.getAddBuilder().add(init);
            }
        }
        for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
            builder.getAddBuilder().add(test);
        }
        // Directly attached inits go after the inherited ones, so the declaring test wins.
        for (TestInit init : test.getInits()) {
            InitStateBuilder<TestInit, ?> builder = inits.get(init.getClass());
            if (!builder.isCursorRouted(init)) {
                builder.getAddBuilder().add(init);
            }
        }
        for (Map.Entry<Class<? extends TestInit>, InitStateBuilder<TestInit, ?>> entry : inits.entrySet()) {
            InitStateBuilder<TestInit, ?> builder = entry.getValue();
            if (TestTimings.isEnabled()) {
                long setupStart = TestTimings.start();
                try {
                    builder.getAddBuilder().build(test);
                } finally {
                    TestTimings.stop("case.before.init.setup." + entry.getKey().getSimpleName(), setupStart);
                }
            } else {
                builder.getAddBuilder().build(test);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends TestInitState<?>> T changeCurrentStatus(Class<? extends TestInit> testInitClass) {
        InitStateBuilder<TestInit, ? extends TestInitState<?>> builder = inits.get(testInitClass);
        if (builder != null) {
            return (T) builder.changeCurrentStatus();
        }
        return null;
    }

    /**
     * Removes the init state of the test. When the root test is left, every setup is applied once
     * more with its default state, so global changes do not leak outside the test tree. All setups
     * are processed even when one of them fails.
     *
     * @param test the test being left
     */
    public void afterTest(Test test) {
        Failure failures = new Failure();
        failures.run(() -> removeInits(test.getInits()));
        for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
            failures.run(() -> builder.getRemoveBuilder().build(test));
        }
        if (test.getParentTest() == null) {
            for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
                failures.run(builder::clear);
            }
        }
        failures.throwIfFailed();
    }

    private void removeInits(List<TestInit> list) {
        ListIterator<TestInit> li = list.listIterator(list.size());
        while (li.hasPrevious()) {
            TestInit init = li.previous();
            inits.get(init.getClass()).getRemoveBuilder().remove(init);
        }
    }
}
