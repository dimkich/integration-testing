package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.format.common.polymorphic.unwrapped.UnwrappedTypeProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Describes a single stubbed call configuration.
 * <p>
 * The instance holds a stub name, a method name (inherited from {@link MethodCall}),
 * arguments and a sequence of values that should be returned or thrown on subsequent
 * invocations. A {@link Throwable} value is thrown, any other value is returned unless it is a
 * {@link StubResultAction}. Argument matching is performed by
 * {@link io.github.dimkich.integration.testing.comparison.ObjectComparisonService}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Accessors(chain = true)
@JsonPropertyOrder({"name", "method", "args", "disabled", "anyArgs", "repeatLast", "argChange", "result"})
public class StubCall extends MethodCall {
    /**
     * Stub name. Usually corresponds to a bean or component name.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;
    /**
     * If {@code true}, this stub call is disabled: argument comparison is skipped and the real
     * method is called without applying configured results.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean disabled;
    /**
     * If {@code true}, argument comparison is skipped and only name/method are checked.
     * Configured results are applied as usual.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean anyArgs;
    /**
     * If {@code true}, the last configured result is repeated on every subsequent invocation.
     * Otherwise, results are cycled.
     */
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean repeatLast;
    /**
     * In-place changes of invocation arguments. Entries with the same {@link ArgChange#getIndex()}
     * form a queue: one entry is selected per invocation, independently for every argument index.
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<ArgChange> argChange;
    /**
     * Sequence of values that will be produced by this stub. A {@link Throwable}
     * value is thrown, any other value is returned unless it is a
     * {@link StubResultAction}.
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<Object> result;
    /**
     * Shared invocation counter for the result sequence and all {@link #argChange} queues.
     */
    @JsonIgnore
    private int callIndex = 0;
    /**
     * Whether this call was used during the current test run.
     * <p>
     * A call is marked as used when it matches a stub invocation or when it is recorded
     * after a real method invocation. Unused calls are removed from leaf tests when the
     * test is updated.
     */
    @JsonIgnore
    private volatile boolean used;

    /**
     * Appends a value to the list of results. A {@link Throwable} value is thrown
     * on invocation, any other value is returned.
     *
     * @param result value that should be returned or thrown on invocation
     */
    public synchronized void addResult(Object result) {
        if (this.result == null) {
            this.result = new ArrayList<>();
        }
        this.result.add(result);
    }

    /**
     * Appends an in-place argument change.
     *
     * @param index zero-based argument index
     * @param value new content of the argument
     */
    public void addArgChange(int index, Object value) {
        if (this.argChange == null) {
            this.argChange = new ArrayList<>();
        }
        ArgChange change = new ArgChange();
        change.setIndex(index);
        change.setValue(value);
        this.argChange.add(change);
    }

    /**
     * Resets the shared invocation counter so that subsequent invocations start
     * from the first configured result and the first entry of every argument-change queue.
     */
    @JsonIgnore
    public synchronized void reset() {
        callIndex = 0;
    }

    /**
     * Returns the current invocation index and advances the counter.
     *
     * @return zero-based index of the current invocation
     */
    public synchronized int nextCallIndex() {
        return callIndex++;
    }

    /**
     * Returns the configured result for the given invocation without changing the counter.
     * If the value is a {@link Throwable}, it is thrown instead. If no results are configured,
     * {@code null} is returned.
     *
     * @param invocationIndex zero-based invocation index
     * @return result value or {@code null} if none
     * @throws Throwable when the selected result is a throwable
     */
    public synchronized Object getResultAtOrThrow(int invocationIndex) throws Throwable {
        if (result == null || result.isEmpty()) {
            return null;
        }
        Object selected = result.get(selectIndex(invocationIndex, result.size()));
        if (selected instanceof Throwable throwable) {
            throw throwable;
        }
        return selected;
    }

    /**
     * Returns the configured result for the next invocation and advances the counter.
     * If the value is a {@link Throwable}, it is thrown instead. If no results are configured,
     * {@code null} is returned. Argument changes are not applied by this method.
     *
     * @return current result value or {@code null} if none
     * @throws Throwable when the current result is a throwable
     */
    @JsonIgnore
    public Object getCurrentResultOrThrow() throws Throwable {
        return getResultAtOrThrow(nextCallIndex());
    }

    /**
     * Applies the selected in-place argument changes for the given invocation.
     * For every argument index exactly one entry is selected from its queue.
     *
     * @param invocationIndex zero-based invocation index
     * @param args invocation arguments
     */
    public void applyArgChanges(int invocationIndex, List<Object> args) {
        if (argChange == null || argChange.isEmpty()) {
            return;
        }
        Map<Integer, List<ArgChange>> queues = new LinkedHashMap<>();
        for (ArgChange change : argChange) {
            if (change == null) {
                throw new IllegalArgumentException("Stub call " + getCallDescription() + ": argChange element is null");
            }
            queues.computeIfAbsent(change.getIndex(), key -> new ArrayList<>()).add(change);
        }
        for (List<ArgChange> queue : queues.values()) {
            ArgChange selected = queue.get(selectIndex(invocationIndex, queue.size()));
            selected.apply(args, getCallDescription());
        }
    }

    private int selectIndex(int invocationIndex, int size) {
        return repeatLast ? Math.min(invocationIndex, size - 1) : invocationIndex % size;
    }

    private String getCallDescription() {
        return name + "." + getMethod();
    }

    /**
     * One configured in-place change of an invocation argument. In XML the new value is
     * unwrapped into the {@code argChange} element and its type is taken from the {@code type}
     * attribute. In JSON, it stays a regular {@code value} property.
     */
    @Data
    @NoArgsConstructor
    @JsonPropertyOrder({"index", "value"})
    public static class ArgChange {
        /**
         * Zero-based index of the method argument.
         */
        @JacksonXmlProperty(isAttribute = true)
        private Integer index;

        /**
         * New content of the argument.
         */
        @JsonUnwrapped
        @UnwrappedTypeProperty("type")
        private Object value;

        void apply(List<Object> args, String call) {
            if (index == null) {
                throw new IllegalArgumentException("Stub call " + call + ": argChange index is not specified");
            }
            if (args == null || index < 0 || index >= args.size()) {
                int argsSize = args == null ? 0 : args.size();
                throw new IllegalArgumentException(context(call) + ": argument index is out of bounds (args size="
                        + argsSize + ")");
            }
            Object target = args.get(index);
            if (value == null) {
                throw new IllegalArgumentException(context(call)
                        + ": argChange value is null; use an empty collection or map of the target type to clear it");
            }
            if (target == null) {
                throw new IllegalArgumentException(context(call) + ": target argument is null");
            }
            applyValue(target, value, call);
        }

        private void applyValue(Object target, Object source, String call) {
            if (target instanceof byte[] targetBytes) {
                applyBytes(targetBytes, source, call);
                return;
            }
            if (target instanceof List<?>) {
                applyList(target, source, call);
                return;
            }
            if (target instanceof Set<?>) {
                applySet(target, source, call);
                return;
            }
            if (target instanceof Map<?, ?>) {
                applyMap(target, source, call);
                return;
            }
            throw new IllegalArgumentException(context(call) + ": unsupported target type "
                    + target.getClass().getName() + " (expected byte[], List, Set or Map)");
        }

        private void applyBytes(byte[] target, Object source, String call) {
            if (!(source instanceof byte[] sourceBytes)) {
                throw typeMismatch(target, source, call);
            }
            if (sourceBytes.length > target.length) {
                throw new IllegalArgumentException(context(call) + ": byte[] value length " + sourceBytes.length
                        + " exceeds target length " + target.length);
            }
            System.arraycopy(sourceBytes, 0, target, 0, sourceBytes.length);
        }

        @SuppressWarnings("unchecked")
        private void applyList(Object target, Object source, String call) {
            if (!(source instanceof List<?> sourceList)) {
                throw typeMismatch(target, source, call);
            }
            List<Object> targetList = (List<Object>) target;
            try {
                targetList.clear();
                targetList.addAll(sourceList);
            } catch (UnsupportedOperationException e) {
                throw cannotModify(target, call, e);
            }
        }

        @SuppressWarnings("unchecked")
        private void applySet(Object target, Object source, String call) {
            if (!(source instanceof Set<?> sourceSet)) {
                throw typeMismatch(target, source, call);
            }
            Set<Object> targetSet = (Set<Object>) target;
            try {
                targetSet.clear();
                targetSet.addAll(sourceSet);
            } catch (UnsupportedOperationException e) {
                throw cannotModify(target, call, e);
            }
        }

        @SuppressWarnings("unchecked")
        private void applyMap(Object target, Object source, String call) {
            if (!(source instanceof Map<?, ?> sourceMap)) {
                throw typeMismatch(target, source, call);
            }
            Map<Object, Object> targetMap = (Map<Object, Object>) target;
            try {
                targetMap.clear();
                targetMap.putAll(sourceMap);
            } catch (UnsupportedOperationException e) {
                throw cannotModify(target, call, e);
            }
        }

        private IllegalArgumentException typeMismatch(Object target, Object source, String call) {
            return new IllegalArgumentException(context(call) + ": target type " + target.getClass().getName()
                    + " does not accept value type " + source.getClass().getName());
        }

        private IllegalStateException cannotModify(Object target, String call, UnsupportedOperationException cause) {
            return new IllegalStateException(context(call) + ": cannot modify " + target.getClass().getName()
                    + " in place", cause);
        }

        private String context(String call) {
            return "Stub call " + call + ", argChange index " + index;
        }
    }
}
