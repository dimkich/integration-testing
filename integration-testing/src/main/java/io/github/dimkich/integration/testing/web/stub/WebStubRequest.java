package io.github.dimkich.integration.testing.web.stub;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.net.URI;

/**
 * Request criteria of a {@link WebStubCall}.
 * <p>
 * The field set mirrors Spring's {@code RequestEntity}: {@code url}, {@code method},
 * {@code headers} and {@code body}. Neutral types are used instead of Spring Web types so
 * that the core module can parse web stubs without a Spring Web dependency.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebStubRequest {
    private URI url;

    /**
     * HTTP method name, for example {@code GET} or {@code POST}. When {@code null}, any method matches.
     */
    private String method;

    @JsonSerialize(as = LinkedMultiValueMapStringString.class)
    @JsonDeserialize(as = LinkedMultiValueMapStringString.class)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private LinkedMultiValueMapStringString headers;

    private Object body;
}
