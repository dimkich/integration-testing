package io.github.dimkich.integration.testing.web.stub;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * HTTP response or network failure produced by a web stub.
 * <p>
 * A response is described by {@code status}, {@code headers} and {@code body}; a network
 * failure is described by {@code fault}. The two kinds are mutually exclusive.
 * <p>
 * The model mirrors the fields of Spring's {@code ResponseEntity} but intentionally uses
 * neutral types so the core module can be used without Spring Web.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebStubResponse {
    @JacksonXmlProperty(isAttribute = true)
    private Integer status;

    /**
     * Network failure type: {@code CONNECTION_RESET} or {@code DROP_CONNECTION}. The value is
     * parsed at request time, so an empty or unknown value is reported as a server error.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String fault;

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private LinkedMultiValueMapStringString headers;

    private Object body;

    /**
     * Returns the status that is actually written to the wire. An omitted {@code status}
     * attribute means the HTTP default status {@code 200}.
     *
     * @return effective HTTP status
     */
    @JsonIgnore
    public int getEffectiveStatus() {
        return status == null ? 200 : status;
    }

    /**
     * Returns whether this response describes a network failure rather than an HTTP response.
     *
     * @return {@code true} when {@code fault} is set
     */
    @JsonIgnore
    public boolean hasFault() {
        return fault != null;
    }

    /**
     * Returns the configured network failure type.
     *
     * @return fault type, or {@code null} when {@code fault} is empty
     * @throws IllegalArgumentException when {@code fault} is not a known type
     */
    @JsonIgnore
    public WebFaultType getFaultType() {
        return fault == null || fault.isEmpty() ? null : WebFaultType.valueOf(fault);
    }

    /**
     * Returns whether any HTTP response field is set.
     *
     * @return {@code true} when {@code status}, {@code headers} or {@code body} is set
     */
    @JsonIgnore
    public boolean hasResponseFields() {
        return status != null || body != null || (headers != null && !headers.isEmpty());
    }
}
