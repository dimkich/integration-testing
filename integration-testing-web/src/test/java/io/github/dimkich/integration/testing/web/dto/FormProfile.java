package io.github.dimkich.integration.testing.web.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Form payload with an optional field. A {@code null} property is written as an empty form
 * parameter, so the test covers the flattening of null values.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FormProfile {
    private String name;
    private String note;
}
