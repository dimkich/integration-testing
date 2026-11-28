package io.github.dimkich.integration.testing.initialization.locale;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Configuration for setting the default JVM locale in integration tests.
 * <p>
 * The {@code locale} attribute sets both {@link java.util.Locale.Category#DISPLAY} and
 * {@link java.util.Locale.Category#FORMAT}. The {@code display} and {@code format} attributes
 * override a single category, so different locales can be used for user-facing messages and
 * for formatting.
 * <p>
 * The value can be a BCP-47 language tag ({@code en-US}, {@code zh-Hant-TW}) or a locale in the
 * JDK form ({@code en_US}, {@code en_US_POSIX}). The value {@code ROOT} selects
 * {@link java.util.Locale#ROOT}.
 * <p>
 * The initialization is stateful: a declaration in a container applies to all tests of the
 * subtree, a declaration in a case applies to all its parts, and a declaration in a part
 * accumulates inside the case like {@link io.github.dimkich.integration.testing.initialization.date.time.DateTimeInit}.
 * Before the first modification the current default locales are captured and restored when the
 * declaration leaves the scope. The root locale is also restored when the whole test tree
 * finishes.
 *
 * <p>XML Examples:
 * <pre>{@code
 * <!-- Set both categories -->
 * <init type="LocaleInit" locale="en-US"/>
 *
 * <!-- Set different locales for display and formatting -->
 * <init type="LocaleInit" display="ru-RU" format="en-US"/>
 *
 * <!-- JDK form and the root locale -->
 * <init type="LocaleInit" locale="ru_RU"/>
 * <init type="LocaleInit" locale="ROOT"/>
 * }</pre>
 *
 * @author dimkich
 * @see TestInit
 * @see LocaleInitState
 * @see LocaleInitSetup
 */
@Getter
@Setter
@ToString
public class LocaleInit extends TestInit {
    /**
     * Locale for both {@link java.util.Locale.Category#DISPLAY} and
     * {@link java.util.Locale.Category#FORMAT}.
     * This is serialized as an XML attribute.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String locale;

    /**
     * Locale for {@link java.util.Locale.Category#DISPLAY} only.
     * Overrides {@link #locale} for the display category.
     * This is serialized as an XML attribute.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String display;

    /**
     * Locale for {@link java.util.Locale.Category#FORMAT} only.
     * Overrides {@link #locale} for the formatting category.
     * This is serialized as an XML attribute.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String format;
}
