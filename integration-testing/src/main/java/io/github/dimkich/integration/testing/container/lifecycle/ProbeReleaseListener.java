package io.github.dimkich.integration.testing.container.lifecycle;

import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.SmartApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.lang.NonNull;

/**
 * Releases the probe containers when an application context is closed or fails before it can be
 * closed normally.
 */
public class ProbeReleaseListener implements SmartApplicationListener {

    @Override
    public boolean supportsEventType(@NonNull Class<? extends ApplicationEvent> eventType) {
        return ContextClosedEvent.class.isAssignableFrom(eventType)
                || ApplicationFailedEvent.class.isAssignableFrom(eventType);
    }

    @Override
    public void onApplicationEvent(@NonNull ApplicationEvent event) {
        ApplicationContext context = getApplicationContext(event);
        if (context != null && context.getEnvironment() instanceof ConfigurableEnvironment environment) {
            ContainerRegistry.instance().release(environment);
        }
    }

    private static ApplicationContext getApplicationContext(ApplicationEvent event) {
        if (event instanceof ContextClosedEvent closed) {
            return closed.getApplicationContext();
        }
        if (event instanceof ApplicationFailedEvent failed) {
            return failed.getApplicationContext();
        }
        return null;
    }
}
