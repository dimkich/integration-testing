package io.github.dimkich.integration.testing.web.stub;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Declaration of an HTTP stub served by the embedded web server.
 * <p>
 * The field set mirrors the structure used by the regular {@code stubCall}: a request
 * description, a queue of responses and runtime flags that are excluded from serialization.
 * Responses are consumed in order and cycle by default; with {@code repeatLast} the last
 * configured response repeats indefinitely.
 */
@Data
@NoArgsConstructor
public class WebStubCall {
    /**
     * Name of the target server. When empty, the stub is applicable to every server.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;
    /**
     * If {@code true}, request criteria are ignored and the stub matches any request on the
     * selected server.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean anyArgs;
    /**
     * If {@code true}, the last configured response is repeated on every subsequent request.
     * Otherwise, responses are cycled.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean repeatLast;

    private WebStubRequest request;

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<WebStubResponse> response = new ArrayList<>();

    @JsonIgnore
    private int responseIndex;

    @JsonIgnore
    private volatile boolean used;

    /**
     * Returns the next configured response and advances the queue. Responses cycle by default;
     * with {@code repeatLast} the last response is repeated indefinitely.
     *
     * @return the next response
     * @throws IllegalStateException when the stub has no responses
     */
    @JsonIgnore
    public synchronized WebStubResponse nextResponse() {
        if (response == null || response.isEmpty()) {
            throw new IllegalStateException("Web stub has no responses: " + describe());
        }
        int index;
        if (repeatLast) {
            index = Math.min(responseIndex, response.size() - 1);
            if (responseIndex < response.size() - 1) {
                responseIndex++;
            }
        } else {
            index = responseIndex % response.size();
            responseIndex++;
        }
        return response.get(index);
    }

    /**
     * Resets the response queue to its first element.
     */
    @JsonIgnore
    public synchronized void reset() {
        responseIndex = 0;
    }

    /**
     * Marks the stub as used during the current test run.
     */
    @JsonIgnore
    public void markUsed() {
        used = true;
    }

    /**
     * Returns whether the stub was matched at least once.
     *
     * @return {@code true} when the stub was used
     */
    @JsonIgnore
    public boolean isUsed() {
        return used;
    }

    /**
     * Validates the stub configuration.
     * <p>
     * A stub without a request declaration matches any request. A request without a URL or
     * with an empty path matches any path; AntPath patterns are allowed as well.
     *
     * @throws IllegalStateException when the configuration is inconsistent
     */
    @JsonIgnore
    public void validate() {
        if (response == null || response.isEmpty()) {
            throw new IllegalStateException("Web stub has no responses: " + describe());
        }
        for (WebStubResponse item : response) {
            if (item == null) {
                throw new IllegalStateException("Web stub has a null response: " + describe());
            }
            if (item.hasFault() && item.hasResponseFields()) {
                throw new IllegalStateException("Web stub response cannot define both response fields and fault: "
                        + describe());
            }
        }
    }

    private String describe() {
        String url = request == null || request.getUrl() == null ? "<no-url>" : request.getUrl().toString();
        return "name=" + name + ", url=" + url;
    }
}
