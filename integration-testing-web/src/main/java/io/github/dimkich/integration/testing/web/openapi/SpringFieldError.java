package io.github.dimkich.integration.testing.web.openapi;

import lombok.Data;

/**
 * Field validation error of a Spring error response body.
 * <p>
 * A dedicated type is used instead of {@code org.springframework.validation.FieldError}, because
 * Jackson cannot restore {@code FieldError} on every Spring Framework version without extra
 * mix-ins.
 */
@Data
public class SpringFieldError {
    private String objectName;
    private String field;
    private Object rejectedValue;
    private boolean bindingFailure;
    private String[] codes;
    private Object[] arguments;
    private String defaultMessage;
    private String code;
}
