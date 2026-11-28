package io.github.dimkich.integration.testing.initialization.bean;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.execution.BeanMethodCall;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.List;

/**
 * Represents a bean-based initialization configuration for integration tests.
 * This class extends {@link io.github.dimkich.integration.testing.initialization.TestInit}
 * and provides a mechanism to initialize beans by invoking specific methods on them.
 *
 * <p>Bean initialization is useful when you need to set up test data or configure
 * beans before running tests. Every call is declared as a separate {@code <call>}
 * element with {@code bean} and {@code method} attributes and optional {@code <arg>}
 * children.
 *
 * <p>Example XML configuration:
 * <pre>{@code
 * <init type="BeanInit" applyTo="TestCase">
 *     <call bean="bean1" method="init"/>
 *     <call bean="bean2" method="setup">
 *         <arg type="Integer">1</arg>
 *     </call>
 * </init>
 * }</pre>
 *
 * @author dimkich
 * @see io.github.dimkich.integration.testing.initialization.TestInit
 */
@Getter
@Setter
@ToString
public class BeanInit extends TestInit {
    /**
     * Bean method calls to execute during test initialization, in declaration order.
     */
    @JsonProperty("call")
    @JacksonXmlElementWrapper(useWrapping = false)
    @JacksonXmlProperty(localName = "call")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<BeanMethod> calls;

    /**
     * A bean method call. The nested class exists only to give the calls value semantics
     * (they are stored in a {@link java.util.Set} by {@link BeanInitState}).
     */
    @Data
    @EqualsAndHashCode(callSuper = true)
    @ToString(callSuper = true)
    public static class BeanMethod extends BeanMethodCall {
    }
}
