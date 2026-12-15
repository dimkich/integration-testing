package io.github.dimkich.integration.testing.execution;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.format.common.serializer.MethodArgDeserializer;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Common part of a method call: the method name and its arguments.
 * <p>
 * In XML the method is an attribute and every argument is a separate {@code <arg>}
 * element. In JSON the arguments are collected into the {@code args} array.
 *
 * @see BeanMethodCall
 * @see StubCall
 */
@Getter
@Setter
public abstract class MethodCall {
    /**
     * Name of the invoked method.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String method;

    /**
     * Arguments passed to the method; {@code null} or an empty list means no arguments.
     */
    @JsonProperty("args")
    @JacksonXmlElementWrapper(useWrapping = false)
    @JacksonXmlProperty(localName = "arg")
    @JsonDeserialize(contentUsing = MethodArgDeserializer.class)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<Object> args;
}
