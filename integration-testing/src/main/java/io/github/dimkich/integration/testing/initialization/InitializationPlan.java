package io.github.dimkich.integration.testing.initialization;

import eu.ciechanowiec.sneakyfun.SneakyConsumer;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.TestHookRunner;
import lombok.Getter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the ordered sequence of initialization steps and init state builders. Setup steps run in
 * their {@link InitSetup#getOrder()} order, and the declarative hook phase is inserted at
 * {@link TestHookRunner#ORDER}.
 */
public class InitializationPlan {
    /**
     * Ordered init builders indexed by their declaration class.
     */
    @Getter
    private final Map<Class<? extends TestInit>, InitStateBuilder<TestInit, ?>> inits;
    private final List<SneakyConsumer<Test, Exception>> steps;

    /**
     * Creates the plan for the given setups and hook runner.
     *
     * @param initSetups    available initialization setups
     * @param testHookRunner runner executing declarative hooks
     */
    @SuppressWarnings("unchecked")
    public InitializationPlan(List<InitSetup<? extends TestInit,
            ? extends TestInitState<?>>> initSetups, TestHookRunner testHookRunner) {
        this.inits = new LinkedHashMap<>();
        this.steps = new ArrayList<>();
        boolean hooksInserted = false;
        for (InitSetup<?, ?> setup : initSetups.stream().sorted().toList()) {
            if (!hooksInserted && setup.getOrder() > TestHookRunner.ORDER) {
                steps.add(testHookRunner::before);
                hooksInserted = true;
            }
            InitStateBuilder<TestInit, ?> builder = new InitStateBuilder<>((InitSetup<TestInit, ?>) setup);
            inits.put(setup.getTestCaseInitClass(), builder);
            steps.add(builder::beforeTest);
        }
        if (!hooksInserted) {
            steps.add(testHookRunner::before);
        }
    }

    /**
     * Executes all initialization steps for the given test element.
     *
     * @param test test element being entered
     * @throws Exception if an initialization step fails
     */
    public void beforeTest(Test test) throws Exception {
        for (SneakyConsumer<Test, Exception> step : steps) {
            step.accept(test);
        }
    }
}
