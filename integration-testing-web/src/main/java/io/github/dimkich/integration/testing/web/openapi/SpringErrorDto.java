package io.github.dimkich.integration.testing.web.openapi;

import lombok.Data;
import org.springframework.validation.FieldError;

import java.util.List;

/**
 * Default Spring error response body of an OpenAPI client.
 */
@Data
public class SpringErrorDto {
    private Integer status;
    private String error;
    private String message;
    private List<FieldError> errors;
    private String path;
}
