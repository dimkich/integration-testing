package io.github.dimkich.integration.testing.container.lifecycle;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ApplicationContextEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.SmartApplicationListener;
import org.springframework.lang.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of live application contexts that take part in the container shutdown.
 * <p>
 * The probe starts containers before Spring, so it cannot inject the application contexts. This
 * listener remembers every refreshed context and forgets it when the context closes or fails.
 * When the JUnit session closes, {@link #beforeContainerStop()} notifies the
 * {@link ContainerShutdownParticipant}s of every live context, so their clients are closed before
 * the containers stop.
 */
@Slf4j
public class ContainerContexts implements SmartApplicationListener {

    private static final Set<ConfigurableApplicationContext> ACTIVE =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    @Override
    public boolean supportsEventType(@NonNull Class<? extends ApplicationEvent> eventType) {
        return ContextRefreshedEvent.class.isAssignableFrom(eventType)
                || ContextClosedEvent.class.isAssignableFrom(eventType)
                || ApplicationFailedEvent.class.isAssignableFrom(eventType);
    }

    @Override
    public void onApplicationEvent(@NonNull ApplicationEvent event) {
        if (event instanceof ContextRefreshedEvent refreshed) {
            ACTIVE.add((ConfigurableApplicationContext) refreshed.getApplicationContext());
            return;
        }
        ConfigurableApplicationContext context = contextOf(event);
        if (context != null) {
            ACTIVE.remove(context);
        }
    }

    /**
     * Notifies the participants of every live context. Must run before the containers stop.
     */
    public static void beforeContainerStop() {
        List<ConfigurableApplicationContext> contexts = new ArrayList<>(ACTIVE);
        for (ConfigurableApplicationContext context : contexts) {
            if (!context.isActive()) {
                ACTIVE.remove(context);
                continue;
            }
            Map<String, ContainerShutdownParticipant> participants;
            try {
                participants = context.getBeansOfType(ContainerShutdownParticipant.class, false, false);
            } catch (RuntimeException e) {
                log.debug("Cannot resolve container shutdown participants: {}", e.getMessage());
                continue;
            }
            for (ContainerShutdownParticipant participant : participants.values()) {
                try {
                    participant.beforeContainerStop();
                } catch (RuntimeException e) {
                    log.debug("Cannot close container clients: {}", e.getMessage());
                }
            }
        }
    }

    private static ConfigurableApplicationContext contextOf(ApplicationEvent event) {
        if (event instanceof ApplicationContextEvent contextEvent) {
            return (ConfigurableApplicationContext) contextEvent.getApplicationContext();
        }
        if (event instanceof ApplicationFailedEvent failed) {
            return failed.getApplicationContext();
        }
        return null;
    }
}
