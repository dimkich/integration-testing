package io.github.dimkich.integration.testing.container.lifecycle;

import io.github.dimkich.integration.testing.container.registration.ContainerBeanRegistrar;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.SmartApplicationListener;
import org.springframework.lang.NonNull;

/**
 * Releases the probe containers when an application context fails before it can be closed
 * normally.
 * <p>
 * A context closed normally releases the containers through {@link ContainerBeanRegistrar}.
 * The registrar is created before ordinary beans and destroyed after them, so clients such as
 * Kafka producers are stopped while their containers are still running.
 * <p>
 * Spring Boot publishes {@link ApplicationFailedEvent} before it closes the failed context.
 * When the registrar has already been instantiated, its destruction callback will release the
 * containers after the remaining beans are destroyed, so the release is skipped here. When the
 * context fails before the registrar exists, no context beans have been created yet and the
 * containers can be stopped immediately.
 */
public class ProbeReleaseListener implements SmartApplicationListener {

    @Override
    public boolean supportsEventType(@NonNull Class<? extends ApplicationEvent> eventType) {
        return ApplicationFailedEvent.class.isAssignableFrom(eventType);
    }

    @Override
    public void onApplicationEvent(@NonNull ApplicationEvent event) {
        if (!(event instanceof ApplicationFailedEvent failed)) {
            return;
        }
        ConfigurableApplicationContext context = failed.getApplicationContext();
        if (context == null || isRegistrarInstantiated(context)) {
            return;
        }
        ContainerRegistry.instance().release(context.getEnvironment());
    }

    /**
     * Returns whether the container release registrar has already been instantiated in the
     * context and will therefore be destroyed together with it.
     *
     * @param context application context
     * @return {@code true} when the registrar is a live singleton of the context
     */
    private static boolean isRegistrarInstantiated(ConfigurableApplicationContext context) {
        ConfigurableListableBeanFactory beanFactory = context.getBeanFactory();
        for (String beanName : beanFactory.getBeanNamesForType(ContainerBeanRegistrar.class, false, false)) {
            if (beanFactory.containsSingleton(beanName)) {
                return true;
            }
        }
        return false;
    }
}
