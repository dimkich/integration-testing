package io.github.dimkich.integration.testing.web.jackson;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import org.springframework.util.MultiValueMap;

public class HttpEntityMixin {
    @JsonCreator
    public HttpEntityMixin(
            @JsonProperty("body") Object body,
            @JsonDeserialize(as = LinkedMultiValueMapStringString.class)
            @JsonProperty("headers") MultiValueMap<String, String> headers) {
    }
}
