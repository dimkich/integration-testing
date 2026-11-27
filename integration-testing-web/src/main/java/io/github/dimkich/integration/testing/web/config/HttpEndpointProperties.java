package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Serde configuration of an HTTP endpoint. {@code request} describes how an incoming request is
 * deserialized, {@code response} describes how the stubbed response is serialized. An endpoint may
 * define defaults and method-specific overrides.
 */
@Data
public class HttpEndpointProperties implements EndpointProperties {
    private String path;
    private StandardSerdeProperties request;
    private StandardSerdeProperties response;
    private Map<String, HttpMethodProperties> methods = new LinkedHashMap<>();
    @NestedConfigurationProperty
    private ExcludedFieldsProperties excludedFields;
}
