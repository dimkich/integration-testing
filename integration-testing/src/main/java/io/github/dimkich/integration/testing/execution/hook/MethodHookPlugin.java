package io.github.dimkich.integration.testing.execution.hook;

import io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin;
import net.bytebuddy.agent.builder.AgentBuilder;

import java.util.Collection;

import static org.springframework.core.annotation.AnnotatedElementUtils.findMergedRepeatableAnnotations;

/**
 * Instrumentation plugin which applies {@link MethodHookAdvice} for every
 * {@link OnMethodEnter} and {@link OnMethodExit} annotation declared on the test class.
 */
public class MethodHookPlugin implements InstrumentationPlugin {

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return !findMergedRepeatableAnnotations(testClass, OnMethodEnter.class).isEmpty() ||
                !findMergedRepeatableAnnotations(testClass, OnMethodExit.class).isEmpty();
    }

    @Override
    public AgentBuilder configureBuilder(Class<?> testClass, AgentBuilder builder) throws Exception {
        Collection<OnMethodEnter> enters = findMergedRepeatableAnnotations(testClass, OnMethodEnter.class);
        for (OnMethodEnter enter : enters) {
            builder = MethodHookSupport.applyEnterHook(builder, enter.pointcut(), enter.when(),
                    enter.action().getDeclaredConstructor().newInstance());
        }
        Collection<OnMethodExit> exits = findMergedRepeatableAnnotations(testClass, OnMethodExit.class);
        for (OnMethodExit exit : exits) {
            builder = MethodHookSupport.applyExitHook(builder, "(" + exit.pointcut() + ") && m.isMethod()",
                    exit.when(), exit.action().getDeclaredConstructor().newInstance());
        }
        return builder;
    }
}
