package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;

import java.lang.reflect.Executable;

/**
 * Exit hook on Spring {@code WebSocketHandler.afterConnectionClosed}. Marks the test connection as
 * closed, so a pending readiness wait completes and frames of a closed session are no longer
 * awaited.
 */
public class WebSocketClosedAction implements MethodAction {

    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        Object session = args.length > 0 ? args[0] : null;
        WsSessionKey key = session == null ? null : WebSocketSessionIntrospection.key(session);
        if (key != null) {
            WebDelivery.wsDelivery().wsSessionClosed(key);
        }
    }
}
