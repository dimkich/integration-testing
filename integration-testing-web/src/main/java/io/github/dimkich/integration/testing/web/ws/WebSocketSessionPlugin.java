package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodHookSupport;
import io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.WebInstrumentationSupport;
import net.bytebuddy.agent.builder.AgentBuilder;

/**
 * Counts WebSocket frames written by Spring applications, tracks the completion of the
 * {@code afterConnectionEstablished} callback, inbound frame processing and the close of a session.
 * The hooks are installed when the test declares {@link EnableTestWeb.HttpClient} and runs in an
 * embedded servlet environment.
 * <p>
 * If the system under test uses another WebSocket implementation, frames are still captured as
 * messages; delivery of the frames must then be covered by a wait-completion annotation on the
 * application side.
 */
public class WebSocketSessionPlugin implements InstrumentationPlugin {
    private static final String WEB_SOCKET_SESSION = "org.springframework.web.socket.WebSocketSession";
    private static final String WEB_SOCKET_HANDLER = "org.springframework.web.socket.WebSocketHandler";

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return WebInstrumentationSupport.isApplicable(testClass, WEB_SOCKET_SESSION);
    }

    @Override
    public AgentBuilder configureBuilder(Class<?> testClass, AgentBuilder builder) {
        String sendPointcut = "t.inherits('" + WEB_SOCKET_SESSION + "') && m.name('sendMessage') && m.isMethod()";
        builder = MethodHookSupport.applyExitHook(builder, sendPointcut, new WebSocketSendAction());
        String establishedPointcut = "t.inherits('" + WEB_SOCKET_HANDLER
                + "') && m.name('afterConnectionEstablished') && m.isMethod()";
        builder = MethodHookSupport.applyEnterHook(builder, establishedPointcut,
                new WebSocketEstablishedStartAction());
        builder = MethodHookSupport.applyExitHook(builder, establishedPointcut,
                new WebSocketEstablishedAction());
        String handlePointcut = "t.inherits('" + WEB_SOCKET_HANDLER
                + "') && m.name('handleMessage') && m.isMethod()";
        builder = MethodHookSupport.applyEnterHook(builder, handlePointcut,
                new WebSocketMessageStartAction());
        builder = MethodHookSupport.applyExitHook(builder, handlePointcut,
                new WebSocketMessageAction());
        String closedPointcut = "t.inherits('" + WEB_SOCKET_HANDLER
                + "') && m.name('afterConnectionClosed') && m.isMethod()";
        return MethodHookSupport.applyExitHook(builder, closedPointcut,
                new WebSocketClosedAction());
    }
}
