package io.github.dimkich.integration.testing.serde;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Collects the roles a serde configuration level reports about itself and validates the
 * combinations of the collected roles.
 *
 * <p>Configuration interfaces report the facts about themselves from
 * {@link TestSerdeProperties#reportRoles(SerdeRoleCollector)}: a property name, the role it
 * plays and, when needed, a condition or a description. The wording of the validation messages
 * belongs to the collector, so a role interface never mentions the properties of another role.
 * A class combining several role interfaces lists them explicitly and calls the corresponding
 * {@code super} methods. The collector is single-use: every configuration level is validated
 * through its own instance.
 *
 * @see TestSerdeProperties#reportRoles(SerdeRoleCollector)
 */
public class SerdeRoleCollector {

    /**
     * Validates a module serde configuration and adds the property path to the error message.
     *
     * @param properties configuration level, may be {@code null}
     * @param path       property path used in the error message
     * @throws IllegalArgumentException when the configuration is invalid
     */
    public static void validate(TestSerdeProperties properties, String path) {
        SerdeRoleCollector collector = new SerdeRoleCollector(path);
        if (properties == null) {
            return;
        }
        properties.reportRoles(collector);
        collector.validate();
    }

    private enum SourceType {
        NON_PARAMETRIC,
        PARAMETRIC
    }

    private record SourceDesc(SourceType type, String propertyName, String roleDescription,
                              String condition) {
    }

    private record DecoratorDesc(String propertyName, String description) {
    }

    private final String path;
    private SourceDesc source;
    private final List<String> optionNames = new ArrayList<>();
    private final List<String> typeOptionNames = new ArrayList<>();
    private DecoratorDesc decorator;

    /**
     * Creates a collector whose failures name the configuration level.
     *
     * @param path property path used in error messages
     */
    public SerdeRoleCollector(String path) {
        this.path = Objects.requireNonNull(path, "path");
    }

    /**
     * Registers a source that cannot be parameterized: an existing bean or a fully qualified
     * class name. Options are not applied to such a source.
     *
     * @param propertyName    the configuration field holding the source
     * @param roleDescription the role of the source for "both sources are set" errors
     * @param condition       the condition of the source for "options have no effect" errors
     * @throws IllegalArgumentException if another source was already registered
     */
    public void addNonParametricSource(String propertyName, String roleDescription, String condition) {
        registerSource(new SourceDesc(SourceType.NON_PARAMETRIC, propertyName, roleDescription, condition));
    }

    /**
     * Registers a source that accepts options: a named provider.
     *
     * @param propertyName    the configuration field holding the source
     * @param roleDescription the role of the source for "both sources are set" errors
     * @throws IllegalArgumentException if another source was already registered
     */
    public void addParametricSource(String propertyName, String roleDescription) {
        registerSource(new SourceDesc(SourceType.PARAMETRIC, propertyName, roleDescription, null));
    }

    /**
     * Registers an option applied to the source.
     *
     * @param propertyName the configuration field (or a combined label) holding the option
     */
    public void addOption(String propertyName) {
        optionNames.add(propertyName);
    }

    /**
     * Registers an option applied only to a source configured in {@code type} (a named provider
     * or a fully qualified class name). Such an option has no effect with a bean reference.
     *
     * @param propertyName the configuration field holding the option
     */
    public void addTypeOption(String propertyName) {
        typeOptionNames.add(propertyName);
    }

    /**
     * Registers a decorator that requires a source to wrap.
     *
     * @param propertyName the configuration field holding the decorator
     * @param description  what the decorator wraps
     */
    public void addDecorator(String propertyName, String description) {
        decorator = new DecoratorDesc(propertyName, description);
    }

    /**
     * Validates the collected roles.
     *
     * @throws IllegalArgumentException if an option has no effect on the registered source or a
     *                                  decorator has no source to wrap
     */
    public void validate() {
        if (!optionNames.isEmpty() && source != null && source.type() == SourceType.NON_PARAMETRIC) {
            throw new IllegalArgumentException(message(String.format(
                    "Field '%s' has no effect when '%s' %s: these fields are applied only to a provider.",
                    String.join("'/'", optionNames), source.propertyName(), source.condition())));
        }
        if (!typeOptionNames.isEmpty() && !isTypeSource()) {
            String options = String.join("'/'", typeOptionNames);
            if (source == null) {
                throw new IllegalArgumentException(message(String.format(
                        "Field '%s' has no effect without a source: these fields are applied only to a "
                                + "source in 'type'.",
                        options)));
            }
            throw new IllegalArgumentException(message(String.format(
                    "Field '%s' has no effect when '%s' %s: these fields are applied only to a source "
                            + "in 'type'.",
                    options, source.propertyName(), source.condition())));
        }
        if (decorator != null && source == null) {
            throw new IllegalArgumentException(message(String.format(
                    "Field '%s' has no effect without a source at the same config level: %s, "
                            + "and there is no source to resolve. Put it next to the source it should wrap.",
                    decorator.propertyName(), decorator.description())));
        }
    }

    private boolean isTypeSource() {
        return source != null && "type".equals(source.propertyName());
    }

    private void registerSource(SourceDesc newSource) {
        if (source != null) {
            throw new IllegalArgumentException(message(String.format(
                    "Both '%s' and '%s' are set on the same serde config. "
                            + "They are mutually exclusive: '%s' %s, '%s' %s. Remove one of them.",
                    source.propertyName(), newSource.propertyName(),
                    source.propertyName(), source.roleDescription(),
                    newSource.propertyName(), newSource.roleDescription())));
        }
        source = newSource;
    }

    private String message(String message) {
        return "Invalid serde config at " + path + ": " + message;
    }
}
