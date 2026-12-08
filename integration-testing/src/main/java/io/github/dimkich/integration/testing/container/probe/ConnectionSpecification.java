package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Set;
import java.util.TreeSet;

/**
 * Specification of the connection properties that affect a container.
 * <p>
 * The probe and the fully resolved application environment must see the same container
 * specification. Only properties declared by
 * {@link NamedContainerProvider#getSpecificationProperties()} are included, so unrelated settings
 * may still come from a remote config source.
 * <p>
 * Endpoint properties published by the probe are ignored. Without that, the environment of the
 * application under test would always differ from the probe environment.
 *
 * @param fingerprint stable hash used to reuse an already started container
 * @param canonical   canonical representation used in diagnostics
 */
record ConnectionSpecification(String fingerprint, String canonical) {

    /**
     * Resolves the specification of one connection from the environment.
     *
     * @param environment environment to read
     * @param provider    container provider
     * @param name        connection name
     * @return resolved specification
     */
    static ConnectionSpecification resolve(ConfigurableEnvironment environment,
                                           NamedContainerProvider<?> provider, String name) {
        String canonical = canonical(environment, provider, name);
        return new ConnectionSpecification(digest(canonical), canonical);
    }

    /**
     * Returns whether another specification has the same fingerprint.
     *
     * @param other specification to compare
     * @return {@code true} when the fingerprints are equal
     */
    boolean matches(ConnectionSpecification other) {
        return fingerprint.equals(other.fingerprint);
    }

    private static String canonical(ConfigurableEnvironment environment,
                                    NamedContainerProvider<?> provider, String name) {
        String connectionPrefix = provider.getPrefix() + "." + name;
        Set<String> propertyNames = new TreeSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!(source instanceof EnumerablePropertySource<?> enumerable)) {
                continue;
            }
            for (String propertyName : enumerable.getPropertyNames()) {
                if (isSpecificationProperty(propertyName, connectionPrefix, provider)
                        && hasNonIgnoredSource(environment, propertyName)) {
                    propertyNames.add(propertyName);
                }
            }
        }
        StringBuilder value = new StringBuilder();
        for (String propertyName : propertyNames) {
            try {
                value.append(propertyName).append('=')
                        .append(environment.getProperty(propertyName)).append('\n');
            } catch (RuntimeException e) {
                throw new IllegalStateException("Cannot resolve container declaration property '"
                        + propertyName + "': the value must be available in the local configuration", e);
            }
        }
        return value.toString();
    }

    private static boolean isSpecificationProperty(String propertyName, String connectionPrefix,
                                                   NamedContainerProvider<?> provider) {
        if (propertyName.equals(connectionPrefix)) {
            return true;
        }
        String childPrefix = connectionPrefix + ".";
        if (!propertyName.startsWith(childPrefix)) {
            return false;
        }
        String child = propertyName.substring(childPrefix.length());
        int dot = child.indexOf('.');
        String root = dot < 0 ? child : child.substring(0, dot);
        return provider.getSpecificationProperties().contains(root);
    }

    /**
     * Returns whether the property is declared by a source other than the probe endpoints.
     * <p>
     * A key published only by the probe (for example a container host) must not be part of the
     * specification. A key that is also declared locally (for example S3 credentials) must be
     * included even when the probe endpoint has higher precedence.
     */
    private static boolean hasNonIgnoredSource(ConfigurableEnvironment environment,
                                               String propertyName) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (isConfigurationPropertiesAdapter(source)) {
                // The adapter exposes every property and hides the real source order.
                continue;
            }
            if (source.containsProperty(propertyName)
                    && !ProbeEndpoints.SOURCE_NAME.equals(source.getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isConfigurationPropertiesAdapter(PropertySource<?> source) {
        return "ConfigurationPropertySourcesPropertySource".equals(
                source.getClass().getSimpleName());
    }

    private static String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                result.append(Character.forDigit((b >> 4) & 0xF, 16));
                result.append(Character.forDigit(b & 0xF, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
