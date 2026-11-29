package io.github.dimkich.integration.testing.message;

/**
 * Normalizes an exception message before it is written to expected test data.
 * <p>
 * Rules are registered by {@link io.github.dimkich.integration.testing.TestSetupModule} and are
 * applied only during serialization of {@code Throwable} and {@link ExceptionDto} messages. They
 * do not change the runtime exception: the stored object keeps its original message.
 * <p>
 * A rule must return a non-null message for a non-null input and should be idempotent: applying
 * it to its own result must not change the result again.
 */
@FunctionalInterface
public interface ExceptionMessageNormalizer {
    /**
     * Returns a rule that leaves messages unchanged.
     *
     * @return identity rule
     */
    static ExceptionMessageNormalizer identity() {
        return message -> message;
    }

    /**
     * Normalizes the message.
     *
     * @param message exception message, never {@code null}
     * @return normalized message, never {@code null}
     */
    String normalize(String message);

    /**
     * Returns a rule that applies this rule first and then the given one.
     *
     * @param after rule applied to the result of this rule
     * @return composed rule
     */
    default ExceptionMessageNormalizer andThen(ExceptionMessageNormalizer after) {
        return message -> after.normalize(normalize(message));
    }
}
