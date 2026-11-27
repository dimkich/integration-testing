package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;

import java.lang.reflect.Executable;

/**
 * Entry hook on Spring {@code WebSocketHandler.handleMessage}. Marks the beginning of an inbound
 * frame for the test connection. Handler decorators may replace the message object before
 * delegating, so the nesting of invocations is counted per thread rather than per message instance.
 */
public class WebSocketMessageStartAction implements MethodAction {

    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        Object session = args.length > 0 ? args[0] : null;
        WsSessionKey key = session == null ? null : WebSocketSessionIntrospection.key(session);
        if (key != null) {
            WebDelivery.wsDelivery().wsHandleStarted(key);
        }
    }
}
