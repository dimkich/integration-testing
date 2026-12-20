package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.initialization.TestHookRunner;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.InvocationTargetException;

/**
 * Declarative lifecycle hook of a test element: calls a method on a Spring bean before or after
 * a test scope.
 * <p>
 * A hook is a flat {@link BeanMethodCall}: {@code bean}, {@code method} and {@code applyTo} are
 * XML attributes, arguments are repeated {@code <arg>} elements. Without {@code applyTo} the hook
 * belongs exactly to the test element where it is declared and runs once when that element is
 * entered (for {@code before}) or left (for {@code after}). With {@code applyTo} the hook is
 * inherited by every node of the selected scope in the declaring subtree.
 *
 * @author dimkich
 * @see Test
 * @see TestHookRunner
 */
@Slf4j
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@JsonPropertyOrder({"applyTo", "bean", "method", "args"})
public class TestHook extends BeanMethodCall {
    /**
     * Scope of the subtree where the hook runs. When absent, the hook belongs to the declaring
     * test element only.
     */
    @JacksonXmlProperty(isAttribute = true)
    private Test.Scope applyTo;

    /**
     * Whether the hook belongs only to its declaring test element and runs once when that
     * element is entered or left.
     *
     * @return {@code true} when {@code applyTo} is not set
     */
    @JsonIgnore
    public boolean isOneTime() {
        return applyTo == null;
    }

    /**
     * Whether the hook is expanded to the given scope.
     *
     * @param scope scope to check
     * @return {@code true} when {@code applyTo} equals the given scope
     */
    public boolean appliesTo(Test.Scope scope) {
        return applyTo == scope;
    }

    /**
     * Invokes this hook on its Spring bean and logs the declaring test element.
     *
     * @param beanMethodInvoker invoker resolving beans and methods
     * @param owner             test element that declared the hook
     * @throws InvocationTargetException if the invoked method throws an exception
     */
    public void invoke(BeanMethodInvoker beanMethodInvoker, Test owner) throws InvocationTargetException {
        log.debug("Test hook {} on {}", this, owner.getFullName());
        beanMethodInvoker.invoke(this);
    }
}
