package io.github.dimkich.integration.testing.web.serde;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.providers.LazyObjectMapper;
import lombok.Getter;
import org.springframework.util.MultiValueMap;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Writes an {@code application/x-www-form-urlencoded} body from a multi-value map, a regular map
 * or an object. Object properties are flattened with dot-separated names; array and collection
 * values become repeated parameters.
 */
@Getter
public class FormUrlEncodedSerializer implements TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> {

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;

    private final LazyObjectMapper lazyObjectMapper;

    public FormUrlEncodedSerializer(String objectMapperRef, BeanResolver beanResolver) {
        this.lazyObjectMapper = new LazyObjectMapper(() -> beanResolver.resolve(objectMapperRef,
                ObjectMapper.class, () -> new ObjectMapper().findAndRegisterModules()));
    }

    @Override
    public ByteBuffer convert(Object input, TestSerdeContext context) {
        if (input == null) {
            return null;
        }
        LinkedMultiValueMapStringString form = toForm(input);
        return TestSerdeConverter.wrap(FormParameters.encode(form).getBytes(StandardCharsets.UTF_8));
    }

    private LinkedMultiValueMapStringString toForm(Object input) {
        if (input instanceof MultiValueMap<?, ?> map) {
            LinkedMultiValueMapStringString form = new LinkedMultiValueMapStringString();
            map.forEach((name, values) -> FormParameters.add(form, String.valueOf(name), values));
            return form;
        }
        if (input instanceof Map<?, ?> map) {
            LinkedMultiValueMapStringString form = new LinkedMultiValueMapStringString();
            map.forEach((name, value) -> FormParameters.add(form, String.valueOf(name), value));
            return form;
        }
        return FormParameters.fromTree(lazyObjectMapper.get().valueToTree(input));
    }
}
