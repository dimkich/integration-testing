package io.github.dimkich.integration.testing.config;

import lombok.experimental.UtilityClass;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Discovery and validation of named connection sections such as
 * {@code integration.testing.s3.connections}.
 * <p>
 * Names are collected from property keys instead of binding the connections map: a connection
 * declared with an empty YAML entry ({@code s3:}) has no child keys and would be dropped by the
 * binder before its settings are published.
 */
@UtilityClass
public class ConnectionNames {

    private static final Pattern CONNECTION_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    /**
     * Collects declared connection names from the property sources.
     *
     * @param environment application environment
     * @param prefix      connection map prefix, for example
     *                    {@code integration.testing.s3.connections}
     * @return declared connection names in property source order
     */
    public static Set<String> from(ConfigurableEnvironment environment, String prefix) {
        String propertyPrefix = normalizedPrefix(prefix);
        Set<String> names = new LinkedHashSet<>();
        for (String propertyName : propertyNames(environment)) {
            if (!propertyName.startsWith(propertyPrefix)) {
                continue;
            }
            String rest = propertyName.substring(propertyPrefix.length());
            int index = rest.indexOf('.');
            String name = index < 0 ? rest : rest.substring(0, index);
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    /**
     * Returns whether the named connection has any child properties.
     * <p>
     * A bare key such as {@code minio:} is flattened into an empty scalar property, which the
     * binder would try to convert into a bean. When there are no child keys, the connection is
     * fully defaulted and the binder must not be called.
     *
     * @param environment application environment
     * @param prefix      connection map prefix
     * @param name        connection name
     * @return {@code true} when at least one child property exists
     */
    public static boolean hasDescendants(ConfigurableEnvironment environment, String prefix, String name) {
        String propertyPrefix = normalizedPrefix(prefix) + name + ".";
        for (String propertyName : propertyNames(environment)) {
            if (propertyName.startsWith(propertyPrefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converts a logical connection name into a Spring Boot property name.
     * <p>
     * Connection names are commonly camelCase ({@code dataSource}), while
     * {@link org.springframework.boot.context.properties.bind.Binder} accepts only canonical
     * names. The conversion lowercases the name and replaces unsupported characters with dots.
     *
     * @param name logical connection name
     * @return canonical property name
     */
    public static String canonical(String name) {
        return ConfigurationPropertyName.adapt(name, '.').toString();
    }

    /**
     * Validates a logical connection name: it is used as a bean-name prefix and as part of the
     * generated property keys, so only simple identifiers are allowed.
     *
     * @param label human-readable connection type, for example {@code S3}
     * @param name  connection name
     * @throws IllegalStateException when the name is not a simple identifier
     */
    public static void validate(String label, String name) {
        if (name == null || !CONNECTION_NAME.matcher(name).matches()) {
            throw new IllegalStateException(label + " connection name '" + name + "' must match "
                    + CONNECTION_NAME.pattern());
        }
    }

    private static String normalizedPrefix(String prefix) {
        return prefix.endsWith(".") ? prefix : prefix + ".";
    }

    private static Set<String> propertyNames(ConfigurableEnvironment environment) {
        Set<String> names = new LinkedHashSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> enumerable) {
                names.addAll(Arrays.asList(enumerable.getPropertyNames()));
            }
        }
        return names;
    }
}
