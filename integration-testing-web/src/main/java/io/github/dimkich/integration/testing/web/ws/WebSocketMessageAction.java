package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;

import java.lang.reflect.Executable;

/**
 * Exit hook on Spring {@code WebSocketHandler.handleMessage}. Decreases the nesting counter of the
 * inbound frame and reports it as handled when the outermost decorator invocation of the thread
 * finishes. A thrown exception does not cancel the report: the application has finished processing
 * the frame. A completion that arrives after the connection state was cleared is ignored.
 */
public class WebSocketMessageAction implements MethodAction {

    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        Object session = args.length > 0 ? args[0] : null;
        WsSessionKey key = session == null ? null : WebSocketSessionIntrospection.key(session);
        if (key != null) {
            WebDelivery.wsDelivery().wsHandleFinished(key);
        }
    }
}
