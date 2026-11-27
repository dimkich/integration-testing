package io.github.dimkich.integration.testing.web.serde;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.providers.LazyObjectMapper;
import lombok.Getter;
import org.springframework.util.MultiValueMap;

import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.util.Map;

/**
 * Reads an {@code application/x-www-form-urlencoded} body.
 * <p>
 * The result depends on the requested target type:
 * <ul>
 *     <li>{@link LinkedMultiValueMapStringString} or another {@code MultiValueMap} keeps repeated
 *     parameters;</li>
 *     <li>{@code Map} becomes a single-value map, where a repeated parameter is a list;</li>
 *     <li>any other type is bound through Jackson, so {@code @JsonProperty}, enums and
 *     {@code BigDecimal} work as usual.</li>
 * </ul>
 */
@Getter
public class FormUrlEncodedDeserializer implements TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> {

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;

    private final Class<Object> outputClass = Object.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final Type targetType;

    private final LazyObjectMapper lazyObjectMapper;

    public FormUrlEncodedDeserializer(Type targetType, String objectMapperRef, BeanResolver beanResolver) {
        this.targetType = targetType;
        this.lazyObjectMapper = new LazyObjectMapper(() -> beanResolver.resolve(objectMapperRef,
                ObjectMapper.class, () -> new ObjectMapper().findAndRegisterModules()));
    }

    @Override
    public Object convert(ByteBuffer input, TestSerdeContext context) {
        if (input == null) {
            return null;
        }
        LinkedMultiValueMapStringString form = FormParameters.parse(input);
        Class<?> rawType = FormParameters.rawType(targetType);
        if (rawType == null || rawType == Object.class || MultiValueMap.class.isAssignableFrom(rawType)) {
            return form;
        }
        if (Map.class.isAssignableFrom(rawType)) {
            return FormParameters.plainMap(form);
        }
        ObjectMapper mapper = lazyObjectMapper.get();
        return mapper.convertValue(FormParameters.toTree(form), mapper.constructType(targetType));
    }
}
