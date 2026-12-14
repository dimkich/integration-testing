package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.container.lifecycle.ContainerShutdownParticipant;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperChangeTracker;
import lombok.extern.slf4j.Slf4j;
import org.apache.zookeeper.ZooKeeper;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.SmartApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.lang.NonNull;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Closes ZooKeeper clients before the container probe stops their container.
 * <p>
 * The probe releases containers in its own {@link ContextClosedEvent} listener. That listener has
 * the lowest precedence, so this listener runs first and closes the session while the server is
 * still available. Otherwise, an open client would reconnect to the stopped container and delay
 * the Spring context shutdown.
 * <p>
 * Change trackers are closed first: their {@code @PreDestroy} removes the framework barrier znode
 * while the client can still write it. Raw {@link ZooKeeper} beans of the application or the test
 * configuration that already exist are closed as well, because they would suffer from the same
 * reconnect delay. Raw clients are closed in daemon threads because a disconnected raw client has
 * no framework request deadline and can otherwise hold the context close for the session timeout.
 * A bean that has not been created yet is not instantiated just to close it.
 * <p>
 * The same cleanup is invoked by {@link ContainerShutdownParticipant} when the JUnit session
 * closes its containers, so an unreachable context shutdown hook cannot leave an open client
 * behind. Both paths are idempotent.
 */
@Slf4j
public class ZookeeperShutdownListener implements SmartApplicationListener, ContainerShutdownParticipant {

    /**
     * Raw application clients have no framework request timeout. Closing a disconnected raw
     * client can wait for the session timeout, so the shutdown listener closes them in the
     * background and does not hold the context close.
     */
    private final ExecutorService rawClientCloser;

    private final ListableBeanFactory beanFactory;

    /**
     * Creates the listener of one application context.
     *
     * @param beanFactory bean factory of the context being closed
     */
    public ZookeeperShutdownListener(ListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
        this.rawClientCloser = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "zookeeper-raw-client-close");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public boolean supportsEventType(@NonNull Class<? extends ApplicationEvent> eventType) {
        return ContextClosedEvent.class.isAssignableFrom(eventType)
                || ApplicationFailedEvent.class.isAssignableFrom(eventType);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public void onApplicationEvent(@NonNull ApplicationEvent event) {
        beforeContainerStop();
    }

    @Override
    public void beforeContainerStop() {
        closeChangeTrackers();
        closeClients();
        closeRawClients();
    }

    private void closeChangeTrackers() {
        forEachBean(ZookeeperChangeTracker.class, tracker -> {
            try {
                tracker.close();
            } catch (RuntimeException e) {
                log.debug("Cannot close ZooKeeper change tracker: {}", e.getMessage());
            }
        });
    }

    private void closeClients() {
        forEachBean(ZookeeperClient.class, client -> {
            try {
                client.close();
            } catch (RuntimeException e) {
                log.debug("Cannot close ZooKeeper client '{}': {}", client.getName(), e.getMessage());
            }
        });
    }

    private void closeRawClients() {
        forEachBean(ZooKeeper.class, zooKeeper ->
                rawClientCloser.execute(() -> closeQuietly(zooKeeper)));
    }

    /**
     * Runs an action for every bean of the given type. A missing factory or a failed lookup must
     * not break the shutdown, so a resolution error is logged and ignored.
     *
     * @param type   bean type
     * @param action action to run for each bean
     * @param <T>    bean type
     */
    private <T> void forEachBean(Class<T> type, Consumer<T> action) {
        try {
            if (beanFactory instanceof ConfigurableListableBeanFactory configurable) {
                for (String name : configurable.getBeanNamesForType(type, false, false)) {
                    // Close only objects that already exist. getBeansOfType() instantiates every
                    // matching bean, which during an ApplicationFailedEvent could create an
                    // application ZooKeeper client just to close it and delay the shutdown.
                    if (!configurable.containsSingleton(name)) {
                        continue;
                    }
                    try {
                        action.accept(configurable.getBean(name, type));
                    } catch (RuntimeException e) {
                        log.debug("Cannot close {} bean '{}': {}", type.getSimpleName(), name,
                                e.getMessage());
                    }
                }
                return;
            }
            Map<String, T> beans = beanFactory.getBeansOfType(type, false, false);
            beans.values().forEach(action);
        } catch (RuntimeException e) {
            log.debug("Cannot resolve {} beans: {}", type.getSimpleName(), e.getMessage());
        }
    }

    private void closeQuietly(ZooKeeper zooKeeper) {
        boolean interrupted = Thread.interrupted();
        try {
            zooKeeper.close();
        } catch (InterruptedException e) {
            interrupted = true;
            log.debug("Interrupted while closing ZooKeeper client");
        } catch (RuntimeException e) {
            log.debug("Cannot close ZooKeeper client: {}", e.getMessage());
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
