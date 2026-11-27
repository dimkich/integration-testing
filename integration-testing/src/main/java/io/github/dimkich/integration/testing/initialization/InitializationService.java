package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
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
        for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
            builder.getAddBuilder().build(test);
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

    public void afterTest(Test test) {
        removeInits(test.getInits());
        for (InitStateBuilder<TestInit, ?> builder : inits.values()) {
            builder.getRemoveBuilder().build(test);
        }
    }

    private void removeInits(List<TestInit> list) {
        ListIterator<TestInit> li = list.listIterator(list.size());
        while (li.hasPrevious()) {
            TestInit init = li.previous();
            inits.get(init.getClass()).getRemoveBuilder().remove(init);
        }
    }
}
