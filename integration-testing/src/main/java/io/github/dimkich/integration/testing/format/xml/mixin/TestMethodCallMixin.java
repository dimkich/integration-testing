package io.github.dimkich.integration.testing.format.xml.mixin;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;

/**
 * XML mix-in for {@link io.github.dimkich.integration.testing.Test} and its subclasses.
 * <p>
 * The common {@link io.github.dimkich.integration.testing.execution.BeanMethodCall} model
 * serializes the bean and method names as attributes, which is convenient for {@code BeanInit},
 * {@code OnTableChangeInit} and {@code StubCall}. For a test element this is not practical:
 * the test {@code name} attribute can already be very long, so the bean method call is written
 * as separate child elements:
 *
 * <pre>{@code
 * <test type="Case" name="...">
 *     <bean>orderService</bean>
 *     <method>create</method>
 *     <arg>ORDER-123</arg>
 * </test>
 * }</pre>
 */
public abstract class TestMethodCallMixin {
    @JacksonXmlProperty(isAttribute = false)
    public abstract String getBean();

    @JacksonXmlProperty(isAttribute = false)
    public abstract void setBean(String bean);

    @JacksonXmlProperty(isAttribute = false)
    public abstract String getMethod();

    @JacksonXmlProperty(isAttribute = false)
    public abstract void setMethod(String method);
}
