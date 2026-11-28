package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.Getter;
import lombok.Setter;

/**
 * Call of a method on a Spring bean.
 * <p>
 * The bean name and the method name are XML attributes, arguments are repeated
 * {@code <arg>} elements. Test cases override the XML representation of the bean
 * and method so that they become child elements, see
 * {@code io.github.dimkich.integration.testing.format.xml.mixin.TestMethodCallMixin}.
 *
 * @see MethodCall
 * @see BeanMethodInvoker
 */
@Getter
@Setter
@JsonPropertyOrder({"bean", "method", "args"})
public abstract class BeanMethodCall extends MethodCall {
    /**
     * Name of the Spring bean whose method is invoked.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String bean;
}
