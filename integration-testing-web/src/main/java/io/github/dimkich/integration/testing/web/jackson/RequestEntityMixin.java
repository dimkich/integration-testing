package io.github.dimkich.integration.testing.web.jackson;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import lombok.Getter;
import lombok.Setter;
import org.springframework.http.HttpMethod;
import org.springframework.util.MultiValueMap;

import java.lang.reflect.Type;
import java.net.URI;

@Getter(onMethod_ = @JsonIgnore)
@Setter(onMethod_ = @JsonIgnore)
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonPropertyOrder({"url", "method", "headers", "body"})
public class RequestEntityMixin {
    private Type type;

    @JsonCreator
    public RequestEntityMixin(
            @JsonProperty("body") Object body,
            @JsonDeserialize(as = LinkedMultiValueMapStringString.class) @JsonProperty("headers") MultiValueMap<String,
                    String> headers,
            @JsonProperty("method") HttpMethod method,
            @JsonProperty("url") URI url) {
    }
}
