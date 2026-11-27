package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Method-specific override of an HTTP endpoint. Only the request and response serde
 * configurations and the excluded fields can be overridden; the endpoint path is defined by its
 * parent.
 */
@Data
public class HttpMethodProperties {
    private StandardSerdeProperties request;
    private StandardSerdeProperties response;
    @NestedConfigurationProperty
    private ExcludedFieldsProperties excludedFields;
}
