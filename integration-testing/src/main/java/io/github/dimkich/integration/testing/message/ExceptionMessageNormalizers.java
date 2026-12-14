package io.github.dimkich.integration.testing.message;

import lombok.experimental.UtilityClass;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Common exception message rules for the libraries used by the test framework.
 * <p>
 * The rules normalize text that changes between library versions and therefore must not be part
 * of expected data. They are registered explicitly by test configurations through
 * {@link io.github.dimkich.integration.testing.TestSetupModule#addExceptionMessageNormalizer};
 * the framework itself applies no rules by default.
 */
@UtilityClass
public class ExceptionMessageNormalizers {
    private static final Pattern JACKSON_SOURCE =
            Pattern.compile("\\s+at \\[Source: .*?; line: \\d+, column: \\d+]", Pattern.DOTALL);
    private static final Pattern JACKSON_KNOWN_PROPERTIES =
            Pattern.compile("(known properties: [^\\n)]*)]\\)");
    private static final Pattern SPRING_HTTP_REQUEST =
            Pattern.compile("^(\\d{3} [^:\\n]*?) on [A-Z]+ request for \"[^\"]*\": (.*)$", Pattern.DOTALL);
    private static final String REDISSON_CHANNEL = ". channel: [id:";

    /**
     * Removes Jackson source locations and the closing bracket of the known-properties list.
     * <p>
     * Jackson appends {@code at [Source: ...; line: N, column: M]} when the exception carries a
     * parser location, and versions before 2.21 also close the known-properties list with
     * {@code ])}. Both fragments depend on the Jackson version rather than on the behaviour under
     * test.
     *
     * @return Jackson message rule
     */
    public static ExceptionMessageNormalizer jackson() {
        return message -> {
            String withoutSource = JACKSON_SOURCE.matcher(message).replaceFirst("");
            return JACKSON_KNOWN_PROPERTIES.matcher(withoutSource).replaceFirst("$1)");
        };
    }

    /**
     * Removes the request information added to HTTP client error messages by Spring 6.2.
     * <p>
     * Spring 6.2 builds messages like
     * {@code 400 Bad Request on GET request for "/path": "body"}; earlier versions produced
     * {@code 400 Bad Request: "body"}. The rule is anchored to a status code, so a user message
     * that merely contains similar words is left unchanged.
     *
     * @return Spring HTTP client error message rule
     */
    public static ExceptionMessageNormalizer springHttp() {
        return message -> {
            Matcher matcher = SPRING_HTTP_REQUEST.matcher(message);
            return matcher.matches() ? matcher.group(1) + ": " + matcher.group(2) : message;
        };
    }

    /**
     * Removes the Redisson channel identifier appended to connection error messages.
     *
     * @return Redisson message rule
     */
    public static ExceptionMessageNormalizer redissonChannel() {
        return message -> {
            int index = message.indexOf(REDISSON_CHANNEL);
            return index >= 0 ? message.substring(0, index) : message;
        };
    }

    /**
     * Normalizes the ZooKeeper {@code NoChildrenForEphemerals} message.
     * <p>
     * The client sometimes stores the full message in the path field, so the code prefix and the
     * path can be repeated. The exact text depends on the code path that built the exception, not
     * on the behaviour under test. The canonical form is the error code without a path.
     *
     * @return ZooKeeper message rule
     */
    public static ExceptionMessageNormalizer zookeeper() {
        String marker = "NoChildrenForEphemerals";
        return message -> message.contains(marker)
                ? "KeeperErrorCode = " + marker
                : message;
    }
}
