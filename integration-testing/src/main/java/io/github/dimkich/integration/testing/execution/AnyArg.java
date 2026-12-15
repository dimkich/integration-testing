package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.github.dimkich.integration.testing.format.common.serializer.AnyArgSerializer;

/**
 * Positional wildcard for a single stub call argument.
 */
@JsonSerialize(using = AnyArgSerializer.class)
public record AnyArg() implements StubArgMatcher {
    /**
     * The canonical wildcard instance used by the framework.
     */
    public static final AnyArg INSTANCE = new AnyArg();

    @Override
    public boolean matches(Object actual) {
        return true;
    }
}
