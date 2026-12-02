package io.github.dimkich.integration.testing.format.dto;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlText;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bean with an XML attribute and text content.
 * <p>
 * {@code @JacksonXmlText} makes the property name empty, so the unwrapped deserializer
 * must not put that empty name into {@code Set.of} twice. The bean is setter-based on purpose:
 * a property-based creator cannot map a text property, whose name is empty, to its parameters.
 */
@Data
@NoArgsConstructor
public class TextContentBean {
    @JacksonXmlProperty(isAttribute = true)
    private String key;

    @JacksonXmlText
    private String content;

    public static TextContentBean of(String key, String content) {
        TextContentBean bean = new TextContentBean();
        bean.setKey(key);
        bean.setContent(content);
        return bean;
    }
}
