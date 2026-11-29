package io.github.dimkich.integration.testing.message;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Serializable snapshot of a throwable, used to persist exceptions in test
 * descriptions and storage diffs.
 *
 * <p>Only the exception type name and its message are kept: stack traces are
 * intentionally dropped so that expected results stay stable across runs.</p>
 *
 * <p>The message is normalized when test data is serialized; see
 * {@link io.github.dimkich.integration.testing.TestSetupModule#addExceptionMessageNormalizer}.
 * The stored object keeps the original runtime message.</p>
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonPropertyOrder({"exceptionType", "message"})
public class ExceptionDto {
    private String exceptionType;
    private String message;

    /**
     * Creates a snapshot with the given type and message.
     *
     * @param exceptionType simple exception type name
     * @param message       exception message
     */
    public ExceptionDto(String exceptionType, String message) {
        this.exceptionType = exceptionType;
        this.message = message;
    }

    /**
     * Creates a snapshot of the given throwable.
     *
     * @param throwable the throwable to capture; its simple class name is used
     *                  as the type and {@link Throwable#getMessage()} as the message
     */
    public ExceptionDto(Throwable throwable) {
        this.exceptionType = throwable.getClass().getSimpleName();
        this.message = throwable.getMessage();
    }
}
