package io.github.dimkich.integration.testing.web.dispatch;

import lombok.Getter;
import org.springframework.util.AntPathMatcher;

/**
 * Value object describing how a request path is matched: an exact path is compared with
 * {@link String#equals(Object)}, a pattern is matched by {@link AntPathMatcher}.
 */
public final class PathPattern {
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final String pattern;
    /**
     * Whether this pattern is an exact path without ant wildcards.
     */
    @Getter
    private final boolean exact;

    private PathPattern(String pattern, boolean exact) {
        this.pattern = pattern;
        this.exact = exact;
    }

    /**
     * Creates a pattern from a configured path.
     *
     * @param pattern configured path, must not be {@code null}
     * @return exact or ant pattern
     */
    public static PathPattern of(String pattern) {
        return new PathPattern(pattern, !isPattern(pattern));
    }

    /**
     * Checks whether the path matches this pattern.
     *
     * @param path request path
     * @return {@code true} when the path matches
     */
    public boolean matches(String path) {
        return exact ? pattern.equals(path) : MATCHER.match(pattern, path);
    }

    /**
     * Checks whether the pattern contains AntPath wildcards.
     *
     * @param pattern configured path
     * @return {@code true} when the path is a pattern rather than an exact path
     */
    public static boolean isPattern(String pattern) {
        return pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0 || pattern.indexOf('{') >= 0;
    }
}
