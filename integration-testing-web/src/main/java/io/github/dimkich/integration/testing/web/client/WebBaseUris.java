package io.github.dimkich.integration.testing.web.client;

import lombok.experimental.UtilityClass;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.net.URI;

/**
 * Resolves the base URL of the application under test.
 */
@UtilityClass
public final class WebBaseUris {

    /**
     * Resolves an explicit base URL or builds the default one for the test environment.
     *
     * @param baseUrl     base URL, may be empty and may contain placeholders
     * @param embedded    whether the application runs in an embedded servlet container
     * @param environment test environment
     * @return resolved base URI, or {@code null} when the embedded port is not known yet
     */
    public static URI resolve(String baseUrl, boolean embedded, Environment environment) {
        String value = baseUrl;
        if (StringUtils.hasText(value)) {
            value = environment.resolveRequiredPlaceholders(value);
        } else if (embedded) {
            String port = environment.getProperty("local.server.port");
            if (!StringUtils.hasText(port)) {
                return null;
            }
            value = "http://localhost:" + port;
        } else {
            value = "http://localhost";
        }
        return URI.create(value);
    }

    /**
     * Resolves the base URL of the application under test and fails when the embedded server port
     * is not known yet.
     *
     * @param baseUrl     explicit base URL, may be empty and may contain placeholders
     * @param embedded    whether the application runs in an embedded servlet container
     * @param environment test environment
     * @param client      client name used in the diagnostic
     * @return resolved base URI
     * @throws IllegalStateException when the base URL cannot be resolved yet
     */
    public static URI resolveRequired(String baseUrl, boolean embedded, Environment environment, String client) {
        URI uri = resolve(baseUrl, embedded, environment);
        if (uri == null) {
            throw new IllegalStateException("Base URL of the " + client + " is not configured yet; "
                    + "the embedded server port is not known");
        }
        return uri;
    }
}
