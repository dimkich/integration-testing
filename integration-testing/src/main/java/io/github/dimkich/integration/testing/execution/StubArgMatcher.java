package io.github.dimkich.integration.testing.execution;

/**
 * Matcher for a single expected stub call argument.
 */
public interface StubArgMatcher {
    /**
     * Checks whether the actual argument matches this matcher.
     *
     * @param actual actual argument value
     * @return {@code true} when the argument matches
     */
    @SuppressWarnings("SameReturnValue")
    boolean matches(Object actual);
}
