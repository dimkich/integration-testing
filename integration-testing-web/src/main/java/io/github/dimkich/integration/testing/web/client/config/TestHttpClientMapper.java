package io.github.dimkich.integration.testing.web.client.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.web.client.TestHttpClientMapperCustomizer;
import lombok.experimental.UtilityClass;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Resolves the mapper of a test HTTP client. An explicit reference selects a bean by name; without
 * one the client gets the same lenient mapper that {@code RestTemplate} creates by default. Context
 * beans are never picked implicitly, so the result does not depend on other beans of the test.
 */
@UtilityClass
final class TestHttpClientMapper {

    /**
     * Resolves and customizes the mapper of one client.
     *
     * @param objectMapperRef name of the mapper bean, may be empty
     * @param beanResolver    resolver of beans by name
     * @param customizers     customizers of the mapper, in bean order
     * @return mapper to use by the client
     */
    static ObjectMapper create(String objectMapperRef, BeanResolver beanResolver,
                               List<TestHttpClientMapperCustomizer> customizers) {
        ObjectMapper mapper = StringUtils.hasText(objectMapperRef)
                ? beanResolver.resolve(objectMapperRef, ObjectMapper.class)
                : Jackson2ObjectMapperBuilder.json()
                        .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                        .build();
        for (TestHttpClientMapperCustomizer customizer : customizers) {
            mapper = customizer.customize(mapper);
        }
        return mapper;
    }
}
