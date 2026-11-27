package io.github.dimkich.integration.testing.web.server;

import io.github.dimkich.integration.testing.web.config.WebBootstrapProperties;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName.Form;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.core.env.Environment;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Binds early server configuration, creates the embedded servers and starts them before
 * ordinary Spring singletons are instantiated.
 * <p>
 * Only servers explicitly declared under {@code integration.testing.web.servers} are created.
 * A server is declared by any property under its name, so the port, SSL, host and endpoint
 * sections are all optional: the port defaults to {@code 0} (an ephemeral port), SSL is
 * disabled and the server binds to {@code localhost}. Global {@code host} and {@code ssl}
 * values are inherited by servers that do not define their own; the port is always per-server.
 * When the property is absent no server is started.
 */
@Slf4j
@RequiredArgsConstructor
public class WebServerBootstrap {
    private static final ConfigurationPropertyName SERVERS =
            ConfigurationPropertyName.of("integration.testing.web.servers");

    private final Environment environment;
    private final Supplier<WebDispatcherFactory> dispatch;
    private final Supplier<WebConfiguration> configuration;

    /**
     * Creates and starts all configured servers.
     *
     * @return started server manager, possibly without servers
     * @throws IllegalStateException when any server cannot be started
     */
    public WebServerManager start() {
        Map<String, WebBootstrapProperties> configured = bindServers();
        Map<String, WebServer> servers = new LinkedHashMap<>();
        for (Map.Entry<String, WebBootstrapProperties> entry : configured.entrySet()) {
            servers.put(entry.getKey(),
                    new NettyWebServer(entry.getKey(), entry.getValue(), dispatch, configuration));
        }
        WebServerManager manager = new WebServerManager(servers);
        if (servers.isEmpty()) {
            log.debug("No embedded web servers configured");
            return manager;
        }
        try {
            manager.start();
            return manager;
        } catch (Throwable e) {
            manager.stop();
            throw new IllegalStateException("Failed to start embedded web servers", e);
        }
    }

    private Map<String, WebBootstrapProperties> bindServers() {
        Binder binder = Binder.get(environment);
        WebBootstrapProperties defaults = globalDefaults();
        Map<String, WebBootstrapProperties> servers = new LinkedHashMap<>();
        for (ConfigurationPropertyName name : serverNames()) {
            String serverName = name.getElement(SERVERS.getNumberOfElements(), Form.ORIGINAL);
            WebBootstrapProperties server = binder.bind(name, Bindable.of(WebBootstrapProperties.class))
                    .orElseGet(WebBootstrapProperties::new);
            servers.put(serverName, merge(defaults, server));
        }
        return servers;
    }

    private WebBootstrapProperties globalDefaults() {
        WebBootstrapProperties defaults = new WebBootstrapProperties();
        defaults.setHost(environment.getProperty("integration.testing.web.host"));
        defaults.setSsl(environment.getProperty("integration.testing.web.ssl", Boolean.class));
        return defaults;
    }

    private static WebBootstrapProperties merge(WebBootstrapProperties defaults, WebBootstrapProperties server) {
        WebBootstrapProperties result = new WebBootstrapProperties();
        result.setHost(server.getHost() == null ? defaults.getHost() : server.getHost());
        result.setPort(server.getPort());
        result.setSsl(server.getSsl() == null ? defaults.getSsl() : server.getSsl());
        return result;
    }

    /**
     * Collects the names of declared servers from all property sources. The names are discovered
     * before binding because the binder drops a map entry when none of its properties is known
     * to {@link WebBootstrapProperties}: a server declared only by endpoint sections must still
     * be started. The original name form is preserved, so camelCase server names keep working.
     */
    private Set<ConfigurationPropertyName> serverNames() {
        Set<ConfigurationPropertyName> names = new LinkedHashSet<>();
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
            if (!(source instanceof IterableConfigurationPropertySource iterable)) {
                continue;
            }
            for (ConfigurationPropertyName name : iterable) {
                if (SERVERS.isAncestorOf(name)) {
                    names.add(name.chop(SERVERS.getNumberOfElements() + 1));
                }
            }
        }
        return names;
    }
}
