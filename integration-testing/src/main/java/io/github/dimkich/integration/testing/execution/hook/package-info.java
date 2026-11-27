/**
 * Method hooks for the system under test: annotations and instrumentation plugins that execute
 * custom actions when methods matching a pointcut are entered or exited.
 *
 * <ul>
 *   <li>{@link io.github.dimkich.integration.testing.execution.hook.OnMethodEnter} — action executed
 *       right after entering a method or constructor;</li>
 *   <li>{@link io.github.dimkich.integration.testing.execution.hook.OnMethodExit} — action executed
 *       when a method exits, both normally and with an exception;</li>
 *   <li>{@link io.github.dimkich.integration.testing.execution.hook.MethodAction} — the action
 *       contract implemented by user code;</li>
 *   <li>{@link io.github.dimkich.integration.testing.execution.hook.MethodHookSupport} — installs
 *       hooks from instrumentation plugins without annotations on the test class.</li>
 * </ul>
 *
 * <p>Hooks are installed by {@code MethodHookPlugin} through the
 * {@link io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin} SPI.
 * A pointcut may use the variables {@code t} (TypeDescriptionWrapper) and
 * {@code m} (MethodDescriptionWrapper), and the {@code when} condition is evaluated
 * dynamically before the action runs.</p>
 */
package io.github.dimkich.integration.testing.execution.hook;
