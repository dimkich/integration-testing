package io.github.dimkich.integration.testing.execution.hook;

import io.github.dimkich.integration.testing.expression.ExpressionFactory;
import io.github.dimkich.integration.testing.expression.PointcutMatch;
import io.github.dimkich.integration.testing.expression.PointcutRegistry;
import io.github.dimkich.integration.testing.expression.PointcutSettings;
import lombok.experimental.UtilityClass;
import net.bytebuddy.agent.builder.AgentBuilder;

/**
 * Installs method hooks declared by pointcut expressions and executed through
 * {@link MethodAction}.
 * <p>
 * The helper is shared by instrumentation plugins that need to intercept a framework method
 * without declaring {@link OnMethodEnter} or {@link OnMethodExit} on the test class.
 */
@UtilityClass
public class MethodHookSupport {

    /**
     * Installs an enter hook with the given pointcut and action.
     *
     * @param builder  agent builder
     * @param pointcut pointcut expression
     * @param action   action executed when a matching method is entered
     * @return extended agent builder
     */
    public static AgentBuilder applyEnterHook(AgentBuilder builder, String pointcut, MethodAction action) {
        return apply(builder, pointcut, null, action, MethodHookAdvice.Enter.class);
    }

    /**
     * Installs an enter hook with the given pointcut, condition and action.
     *
     * @param builder  agent builder
     * @param pointcut pointcut expression
     * @param when     condition evaluated before the action runs
     * @param action   action executed when a matching method is entered
     * @return extended agent builder
     */
    public static AgentBuilder applyEnterHook(AgentBuilder builder, String pointcut, String when,
                                              MethodAction action) {
        return apply(builder, pointcut, when, action, MethodHookAdvice.Enter.class);
    }

    /**
     * Installs an exit hook with the given pointcut and action.
     *
     * @param builder  agent builder
     * @param pointcut pointcut expression
     * @param action   action executed when a matching method exits
     * @return extended agent builder
     */
    public static AgentBuilder applyExitHook(AgentBuilder builder, String pointcut, MethodAction action) {
        return apply(builder, pointcut, null, action, MethodHookAdvice.Exit.class);
    }

    /**
     * Installs an exit hook with the given pointcut, condition and action.
     *
     * @param builder  agent builder
     * @param pointcut pointcut expression
     * @param when     condition evaluated before the action runs
     * @param action   action executed when a matching method exits
     * @return extended agent builder
     */
    public static AgentBuilder applyExitHook(AgentBuilder builder, String pointcut, String when,
                                             MethodAction action) {
        return apply(builder, pointcut, when, action, MethodHookAdvice.Exit.class);
    }

    private static AgentBuilder apply(AgentBuilder builder, String pointcut, String when,
                                      MethodAction action, Class<?> advice) {
        PointcutMatch match = ExpressionFactory.createPointcutMatch(pointcut);
        PointcutSettings settings = PointcutRegistry.get(match.getPointcutId());
        if (when != null) {
            settings.setWhen(ExpressionFactory.createInvokePredicate(when));
        }
        settings.setAction(action);
        return match.apply(builder, advice);
    }
}
