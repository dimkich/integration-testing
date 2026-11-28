package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * Describes a single stubbed call configuration.
 * <p>
 * The instance holds a stub name, a method name (inherited from {@link MethodCall}),
 * arguments and a sequence of values that should be returned or thrown on subsequent
 * invocations. A {@link Throwable} value is thrown, any other value is returned. Argument
 * matching is performed by {@link io.github.dimkich.integration.testing.comparison.ObjectComparisonService}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Accessors(chain = true)
@JsonPropertyOrder({"name", "method", "args", "disabled", "result"})
public class StubCall extends MethodCall {
    /**
     * Stub name. Usually corresponds to a bean or component name.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;
    /**
     * If {@code true}, argument comparison is skipped and only name/method are checked.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean disabled;
    /**
     * Sequence of values that will be produced by this stub. A {@link Throwable}
     * value is thrown, any other value is returned.
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<Object> result;
    @JsonIgnore
    private int resultIndex = 0;
    /**
     * Whether this call was used during the current test run.
     * <p>
     * A call is marked as used when it matches a stub invocation or when it is recorded
     * after a real method invocation. Unused calls are removed from leaf tests when the
     * test is updated.
     */
    @JsonIgnore
    private boolean used;

    /**
     * Appends a value to the list of results. A {@link Throwable} value is thrown
     * on invocation, any other value is returned.
     *
     * @param result value that should be returned or thrown on invocation
     */
    public void addResult(Object result) {
        if (this.result == null) {
            this.result = new ArrayList<>();
        }
        this.result.add(result);
    }

    /**
     * Resets the internal result index so that subsequent invocations start
     * from the first configured result.
     */
    @JsonIgnore
    public void reset() {
        resultIndex = 0;
    }

    /**
     * Returns the current configured result value for this invocation and advances
     * the internal index. If the value is a {@link Throwable}, it is thrown instead.
     * If no results are configured, {@code null} is returned.
     *
     * @return current result value or {@code null} if none
     * @throws Throwable when the current result is a throwable
     */
    @JsonIgnore
    public Object getCurrentResultOrThrow() throws Throwable {
        if (this.result == null) {
            return null;
        }
        Object r = result.get(resultIndex % result.size());
        resultIndex++;
        if (r instanceof Throwable e) {
            throw e;
        }
        return r;
    }
}
