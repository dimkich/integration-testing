package io.github.dimkich.integration.testing.initialization.locale;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.util.Locale;

/**
 * State of {@link LocaleInit}: the effective locales of the current test level.
 * <p>
 * The state keeps the display and formatting categories separately. A {@code null} category
 * means that the declaration does not specify it; merging keeps the inherited value. The default
 * state always has both categories set, so a state applied to the JVM is complete.
 * <p>
 * A nested declaration overrides only the categories it specifies, so an inherited value of the
 * other category is kept.
 *
 * @author dimkich
 * @see TestInitState
 * @see LocaleInit
 * @see LocaleInitSetup
 */
@Getter
@ToString
@EqualsAndHashCode
@AllArgsConstructor
public class LocaleInitState implements TestInitState<LocaleInitState> {
    /**
     * Target locale for {@link Locale.Category#DISPLAY}, or {@code null} when the declaration
     * does not specify it.
     */
    private Locale display;

    /**
     * Target locale for {@link Locale.Category#FORMAT}, or {@code null} when the declaration
     * does not specify it.
     */
    private Locale format;

    /**
     * Merges a state of a nested level into this one: a non-null category of the given state
     * overrides the same category of this state, a null category keeps the inherited value.
     *
     * @param state the state to merge with this state (must not be null)
     * @return this state instance
     */
    @Override
    public LocaleInitState merge(LocaleInitState state) {
        if (state != null) {
            if (state.display != null) {
                display = state.display;
            }
            if (state.format != null) {
                format = state.format;
            }
        }
        return this;
    }

    /**
     * Creates a copy of this state, so that a nested level can override values without
     * affecting the state of the parent level.
     *
     * @return a new state instance with the same categories
     */
    @Override
    public LocaleInitState copy() {
        return new LocaleInitState(display, format);
    }
}
