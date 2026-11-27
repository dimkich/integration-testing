package io.github.dimkich.integration.testing.web.config;

import lombok.Data;

/**
 * Early-binding projection of server configuration. Only the data needed to start a server is
 * declared here; serde properties are bound later by {@link WebProperties}.
 * <p>
 * All fields are optional. Unspecified values are inherited from the global configuration or
 * fall back to {@code localhost}, port {@code 0} (an ephemeral port chosen by the OS) and
 * disabled SSL. A server is declared by any property under
 * {@code integration.testing.web.servers.<name>}.
 * <p>
 * The full {@link WebServerProperties} cannot be bound here: the manual {@code Binder} used
 * during {@code BeanDefinitionRegistryPostProcessor} does not see
 * {@code @ConfigurationPropertiesBinding} beans, so binding {@code java.lang.reflect.Type}
 * fields would fail.
 */
@Data
public class WebBootstrapProperties {
    private Integer port;
    private Boolean ssl;
    private String host;

    /**
     * Returns the listening port, or {@code 0} when it is not configured.
     *
     * @return effective port
     */
    public int effectivePort() {
        return port == null ? WebProperties.DEFAULT_PORT : port;
    }

    /**
     * Returns whether TLS is enabled; disabled when it is not configured.
     *
     * @return effective SSL flag
     */
    public boolean effectiveSsl() {
        return ssl == null ? WebProperties.DEFAULT_SSL : ssl;
    }

    /**
     * Returns the bind host, or {@code localhost} when it is not configured.
     *
     * @return effective host
     */
    public String effectiveHost() {
        return host == null ? WebProperties.DEFAULT_HOST : host;
    }
}
