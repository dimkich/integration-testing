package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;

/**
 * Exit hook on Spring {@code WebSocketSession.sendMessage} that counts frames the system under test
 * writes. The action counts control frames (ping and pong) separately: they do not appear as
 * messages and cannot serve as readiness evidence for a test client. The action binds data frames to
 * the test connection key, so delivery waits only for frames of the same connection. It counts a
 * fragmented message once, when the system under test writes its final fragment, because the test
 * client publishes the assembled message as a single frame.
 * <p>
 * The module has no compile-time dependency on {@code spring-websocket}, so the action reads the
 * last-fragment flag reflectively and recognizes message classes by their simple names. The action
 * caches lookups per class.
 * <p>
 * Session decorators delegate to the wrapped session, so the action skips calls on a decorator:
 * otherwise it would count one frame twice.
 */
@Slf4j
public class WebSocketSendAction implements MethodAction {
    private static final ClassValue<Method> IS_LAST = new ClassValue<>() {
        @Override
        protected Method computeValue(@NonNull Class<?> type) {
            try {
                return type.getMethod("isLast");
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    };

    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        if (thrown != null || WebSocketSessionIntrospection.isDecorator(target)) {
            return;
        }
        Boolean open = WebSocketSessionIntrospection.isOpen(target);
        if (open != null && !open) {
            return;
        }
        if (isPartialFrame(args)) {
            return;
        }
        log.debug("WebSocket frame sent by the system under test");
        boolean controlFrame = isControlFrame(args);
        WebDelivery.wsDelivery().recordWsOutbound(WebSocketSessionIntrospection.key(target), controlFrame);
    }

    private static boolean isPartialFrame(Object[] args) {
        if (args.length == 0 || args[0] == null) {
            return false;
        }
        Method isLast = IS_LAST.get(args[0].getClass());
        if (isLast == null) {
            return false;
        }
        try {
            return Boolean.FALSE.equals(isLast.invoke(args[0]));
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.debug("Failed to read the last-fragment flag of a WebSocket message", e);
            return false;
        }
    }

    private static boolean isControlFrame(Object[] args) {
        if (args.length == 0 || args[0] == null) {
            return false;
        }
        String type = args[0].getClass().getSimpleName();
        return "PingMessage".equals(type) || "PongMessage".equals(type);
    }
}
