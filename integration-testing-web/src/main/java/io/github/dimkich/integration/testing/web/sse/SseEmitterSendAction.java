package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.execution.hook.MethodAction;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.lang.reflect.Executable;

/**
 * Exit hook on {@code SseEmitter.send(SseEventBuilder)} that records the id of the written event.
 */
public class SseEmitterSendAction implements MethodAction {
    @Override
    public void execute(Object target, Executable method, Object[] args, Object returnValue, Throwable thrown) {
        if (thrown != null || args.length != 1 || !(args[0] instanceof SseEmitter.SseEventBuilder)) {
            return;
        }
        WebDelivery.sseDelivery().recordSse(SseEmitterEventId.extract(args[0]));
    }
}
