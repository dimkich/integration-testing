package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.execution.hook.MethodHookSupport;
import io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.WebInstrumentationSupport;
import net.bytebuddy.agent.builder.AgentBuilder;

/**
 * Records ids of Server-Sent Events written by Spring MVC applications. The hook is installed when
 * the test declares {@link EnableTestWeb.HttpClient} and runs in an embedded servlet environment.
 * <p>
 * No test-side code is required: events with an id sent through
 * {@code SseEmitter.send(SseEventBuilder)} are tracked while a test subscription is open, and the
 * wait-completion loop blocks until the test client has received them. Events without an id are
 * not tracked.
 */
public class SseEmitterPlugin implements InstrumentationPlugin {
    private static final String SSE_EMITTER = "org.springframework.web.servlet.mvc.method.annotation.SseEmitter";

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return WebInstrumentationSupport.isApplicable(testClass, SSE_EMITTER);
    }

    @Override
    public AgentBuilder configureBuilder(Class<?> testClass, AgentBuilder builder) {
        String pointcut = "t.name('" + SSE_EMITTER + "') && m.name('send') && m.isMethod()";
        return MethodHookSupport.applyExitHook(builder, pointcut, new SseEmitterSendAction());
    }
}
