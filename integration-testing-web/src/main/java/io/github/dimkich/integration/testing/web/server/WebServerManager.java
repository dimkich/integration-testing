package io.github.dimkich.integration.testing.web.server;

import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.util.concurrent.DefaultThreadFactory;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Owns the shared Netty event loop groups and all embedded web servers of the current Spring
 * context and exposes their runtime addresses. Each server resolves its dispatcher lazily, so
 * the manager does not depend on the dispatch package.
 * <p>
 * The worker pool is intentionally small: these servers handle test traffic, so the Netty default
 * of {@code 2 * CPU} threads only adds startup and shutdown work. The pool can be overridden with
 * the standard {@code io.netty.eventLoopThreads} system property.
 */
@Slf4j
public class WebServerManager implements SmartLifecycle {
    private static final int MIN_WORKER_THREADS = 2;
    private static final int MAX_WORKER_THREADS = 4;

    /**
     * Servers by name, in declaration order. The map is a live view owned by this manager.
     */
    @Getter
    private final Map<String, WebServer> servers;
    private volatile boolean running;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;

    public WebServerManager(Map<String, WebServer> servers) {
        this.servers = new LinkedHashMap<>(servers);
    }

    /**
     * Checks whether a server with the given name exists.
     *
     * @param name server name
     * @return {@code true} when the server is configured
     */
    public boolean hasServer(String name) {
        return servers.containsKey(name);
    }

    /**
     * Returns the URL of a server in the form {@code http(s)://host:port}.
     *
     * @param name server name
     * @return server URL
     */
    public String getUrl(String name) {
        return getServer(name).getUrl();
    }

    /**
     * Returns a started server by name.
     *
     * @param name server name
     * @return server
     * @throws IllegalStateException when no server with the name exists
     */
    public WebServer getServer(String name) {
        WebServer server = servers.get(name);
        if (server == null) {
            throw new IllegalStateException("Web server [" + name + "] is not configured. Known servers: "
                    + servers.keySet());
        }
        return server;
    }

    /**
     * Returns the actual port and URL of every server for publication in the Spring environment.
     *
     * @return environment properties
     */
    public Map<String, Object> getEnvironmentProperties() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (WebServer server : servers.values()) {
            String prefix = "integration.testing.web.servers." + server.getName();
            result.put(prefix + ".port", server.getActualPort());
            result.put(prefix + ".url", server.getUrl());
        }
        return result;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        if (servers.isEmpty()) {
            running = true;
            return;
        }
        bossGroup = new NioEventLoopGroup(1, new DefaultThreadFactory("web-boss", true));
        workerGroup = new NioEventLoopGroup(workerThreads(), new DefaultThreadFactory("web-worker", true));
        try {
            for (WebServer server : servers.values()) {
                server.start(bossGroup, workerGroup);
            }
            running = true;
        } catch (Throwable e) {
            try {
                stopServers();
            } finally {
                shutdownGroups();
            }
            throw e;
        }
    }

    @Override
    public synchronized void stop() {
        log.debug("Stopping web servers: {}", servers.keySet());
        try {
            stopServers();
        } finally {
            running = false;
            shutdownGroups();
        }
    }

    private void stopServers() {
        for (WebServer server : servers.values()) {
            try {
                server.stop();
            } catch (RuntimeException e) {
                log.warn("Failed to stop web server [{}]", server.getName(), e);
            }
        }
    }

    private static int workerThreads() {
        int defaultThreads = Math.max(MIN_WORKER_THREADS,
                Math.min(MAX_WORKER_THREADS, Runtime.getRuntime().availableProcessors()));
        Integer configured = Integer.getInteger("io.netty.eventLoopThreads");
        return configured == null || configured <= 0 ? defaultThreads : configured;
    }

    private void shutdownGroups() {
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
            bossGroup = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
            workerGroup = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MIN_VALUE + 100;
    }
}
