package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;

import java.lang.reflect.Executable;

/**
 * Exit hook on Spring {@code WebSocketHandler.afterConnectionEstablished}. Signals the test client
 * that the application callback has completed, reports how many data frames the callback wrote and
 * whether the session is still open. A closed session is reported separately so the client can
 * wait for the close before using the connection.
 */
public class WebSocketEstablishedAction implements MethodAction {

    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        Object session = args.length > 0 ? args[0] : null;
        WsSessionKey key = session == null ? null : WebSocketSessionIntrospection.key(session);
        if (key == null) {
            return;
        }
        if (thrown != null) {
            WebDelivery.wsDelivery().wsCallbackAborted(key);
            return;
        }
        Boolean open = WebSocketSessionIntrospection.isOpen(session);
        if (open == null) {
            WebDelivery.wsDelivery().wsCallbackAborted(key);
            return;
        }
        WebDelivery.wsDelivery().wsCallbackFinished(key, open);
    }
}
