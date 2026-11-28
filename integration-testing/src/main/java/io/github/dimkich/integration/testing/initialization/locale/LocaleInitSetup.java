package io.github.dimkich.integration.testing.initialization.locale;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import lombok.extern.slf4j.Slf4j;

import java.util.IllformedLocaleException;
import java.util.Locale;

/**
 * Implementation of {@link InitSetup} that sets the default JVM locale for the time of the
 * declaration's scope.
 * <p>
 * The setup keeps the effective display and formatting locales separately. The default state,
 * created before the first modification, captures the current values of
 * {@link Locale.Category#DISPLAY} and {@link Locale.Category#FORMAT}. A declaration that does not
 * specify a category inherits the value from its enclosing scope, so every applied state is
 * complete. The default state is restored when the initialization leaves the scope and when the
 * whole test tree finishes.
 * <p>
 * When the whole test tree finishes, the captured default state is applied as a regular state
 * transition, so a declaration in the root container does not leak into the next test classes
 * running in the same JVM.
 * <p>
 * The setup runs together with
 * {@link io.github.dimkich.integration.testing.initialization.date.time.DateTimeInitSetup}
 * before all other initializations, so beans and storages already see the configured locale.
 *
 * @author dimkich
 * @see InitSetup
 * @see LocaleInit
 * @see LocaleInitState
 */
@Slf4j
public class LocaleInitSetup implements InitSetup<LocaleInit, LocaleInitState> {
    /**
     * Returns the class of test initialization configuration that this setup handles.
     *
     * @return the {@link LocaleInit} class
     */
    @Override
    public Class<LocaleInit> getTestCaseInitClass() {
        return LocaleInit.class;
    }

    /**
     * Returns the default state with the current JVM locales.
     * <p>
     * The state is created lazily, right before the first {@link LocaleInit} is applied, so it
     * captures the original values of both categories. The default state stays at the bottom of
     * the state stack and is applied as the target state when the whole test tree finishes.
     *
     * @return a new {@link LocaleInitState} instance with the captured display and formatting locales
     */
    @Override
    public LocaleInitState defaultState() {
        return new LocaleInitState(
                Locale.getDefault(Locale.Category.DISPLAY),
                Locale.getDefault(Locale.Category.FORMAT));
    }

    /**
     * Runs together with the date and time initialization, before bean properties, storages and
     * bean method calls, so all later initializations observe the configured locale.
     *
     * @return the order value {@code 0}
     */
    @Override
    public Integer getOrder() {
        return 0;
    }

    /**
     * Converts a {@link LocaleInit} configuration into a {@link LocaleInitState}.
     * <p>
     * The {@code locale} attribute sets both categories. The {@code display} and {@code format}
     * attributes override their own category and have priority over {@code locale}.
     *
     * @param init the locale initialization configuration to convert
     * @return a state object with the effective locales of both categories
     * @throws IllegalArgumentException if an attribute contains an invalid locale value
     */
    @Override
    public LocaleInitState convert(LocaleInit init) {
        Locale locale = parseLocale(init.getLocale(), "locale");
        Locale display = init.getDisplay() == null ? locale : parseLocale(init.getDisplay(), "display");
        Locale format = init.getFormat() == null ? locale : parseLocale(init.getFormat(), "format");
        return new LocaleInitState(display, format);
    }

    /**
     * Applies the effective state to the JVM default locales.
     * <p>
     * The state is complete: the default state contains the original values, and merging a
     * declaration resolves the categories it does not specify to the inherited values. When the
     * root test is left, the captured default state is applied and restores both categories.
     *
     * @param oldState the previous state (ignored, because the setup applies absolute values)
     * @param newState the new state to apply
     * @param test     the test the state is applied to
     */
    @Override
    public void apply(LocaleInitState oldState, LocaleInitState newState, Test test) {
        log.debug("Locale init: display={}, format={}", newState.getDisplay(), newState.getFormat());
        applyLocales(newState.getDisplay(), newState.getFormat());
    }

    /**
     * Sets the JVM default locales.
     * <p>
     * {@link Locale#setDefault(Locale)} updates {@link Locale#getDefault()} together with both
     * categories, while the category setters leave {@link Locale#getDefault()} unchanged.
     * Therefore, the formatting locale is applied through {@code setDefault(Locale)}, and the
     * display category is adjusted afterward when it differs.
     *
     * @param display the target display locale
     * @param format  the target formatting locale
     */
    private static void applyLocales(Locale display, Locale format) {
        if (!format.equals(Locale.getDefault())
                || !format.equals(Locale.getDefault(Locale.Category.FORMAT))) {
            Locale.setDefault(format);
        }
        if (!display.equals(Locale.getDefault(Locale.Category.DISPLAY))) {
            Locale.setDefault(Locale.Category.DISPLAY, display);
        }
    }

    /**
     * Parses a locale value.
     * <p>
     * A value containing a hyphen is treated as a BCP-47 language tag. A value containing
     * underscores is treated as a JDK locale ({@code language_COUNTRY_VARIANT}). The special
     * value {@code ROOT} selects {@link Locale#ROOT}.
     *
     * @param value     the attribute value, may be {@code null}
     * @param attribute the attribute name used in error messages
     * @return the parsed locale, or {@code null} when the value is {@code null}
     * @throws IllegalArgumentException if the value is empty or invalid
     */
    private static Locale parseLocale(String value, String attribute) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(
                    "Empty '" + attribute + "' in LocaleInit; use ROOT for the root locale");
        }
        if ("ROOT".equalsIgnoreCase(text)) {
            return Locale.ROOT;
        }
        try {
            Locale.Builder builder = new Locale.Builder();
            if (text.indexOf('-') >= 0) {
                return builder.setLanguageTag(text).build();
            }
            String[] parts = text.split("_", -1);
            if (parts.length > 3 || parts[0].isEmpty()) {
                throw new IllegalArgumentException(
                        "Invalid '" + attribute + "' in LocaleInit: " + value);
            }
            builder.setLanguage(parts[0]);
            if (parts.length > 1 && !parts[1].isEmpty()) {
                builder.setRegion(parts[1]);
            }
            if (parts.length > 2 && !parts[2].isEmpty()) {
                builder.setVariant(parts[2]);
            }
            return builder.build();
        } catch (IllformedLocaleException e) {
            throw new IllegalArgumentException(
                    "Invalid '" + attribute + "' in LocaleInit: " + value, e);
        }
    }
}
