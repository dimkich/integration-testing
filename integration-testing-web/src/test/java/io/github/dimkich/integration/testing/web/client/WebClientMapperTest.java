package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests how a test HTTP client obtains its mapper: an explicit reference selects a named bean,
 * without one the client uses the lenient RestTemplate-style mapper regardless of context beans,
 * and customizers may adjust the result.
 */
@EnableTestWeb(httpClients = {
        @EnableTestWeb.HttpClient,
        @EnableTestWeb.HttpClient(beanName = "admin", objectMapperRef = "clientMapper")
})
@SpringBootTest(classes = {MiniApplication.class, WebClientMapperTest.MapperConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
class WebClientMapperTest {
    @Autowired
    @Qualifier("testHttpClient")
    private TestHttpClient defaultClient;

    @Autowired
    @Qualifier("admin")
    private TestHttpClient refClient;

    @Autowired
    @Qualifier("primaryMapper")
    private ObjectMapper primaryMapper;

    @Autowired
    @Qualifier("clientMapper")
    private ObjectMapper clientMapper;

    @Test
    void defaultMapperIgnoresContextBeans() {
        ObjectMapper mapper = defaultClient.getObjectMapper();
        assertThat(mapper).isNotSameAs(primaryMapper).isNotSameAs(clientMapper);
        assertThat(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();
        assertThat(mapper.isEnabled(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)).isFalse();
    }

    @Test
    void explicitRefSelectsNamedMapper() {
        ObjectMapper mapper = refClient.getObjectMapper();
        assertThat(mapper).isNotSameAs(primaryMapper);
        assertThat(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isTrue();
    }

    @Test
    void customizerAdjustsMapperOfEveryClient() {
        assertThat(defaultClient.getObjectMapper().isEnabled(SerializationFeature.INDENT_OUTPUT)).isTrue();
        assertThat(refClient.getObjectMapper().isEnabled(SerializationFeature.INDENT_OUTPUT)).isTrue();
    }

    /**
     * Mapper beans of the test application. Both are strict, while the default client mapper must
     * stay lenient; the named one is used by the {@code admin} client.
     */
    @TestConfiguration
    static class MapperConfig {
        @Bean
        @Primary
        ObjectMapper primaryMapper() {
            return strictMapper();
        }

        @Bean
        ObjectMapper clientMapper() {
            return strictMapper();
        }

        @Bean
        TestHttpClientMapperCustomizer mapperCustomizer() {
            return mapper -> mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
        }

        private ObjectMapper strictMapper() {
            return new ObjectMapper().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        }
    }
}
