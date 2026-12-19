package io.github.dimkich.integration.testing.web.config;

import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.web.jackson.HttpClientErrorExceptionMixin;
import io.github.dimkich.integration.testing.web.jackson.HttpEntityMixin;
import io.github.dimkich.integration.testing.web.jackson.HttpHeadersSerializer;
import io.github.dimkich.integration.testing.web.jackson.HttpMethodMixin;
import io.github.dimkich.integration.testing.web.jackson.HttpServerErrorExceptionMixin;
import io.github.dimkich.integration.testing.web.jackson.HttpStatusMixin;
import io.github.dimkich.integration.testing.web.jackson.RequestEntityMixin;
import io.github.dimkich.integration.testing.web.jackson.ResponseEntityMixin;
import io.github.dimkich.integration.testing.web.jackson.RestClientResponseExceptionMixin;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.SpringHandlerInstantiator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Registers Jackson mixins for Spring HTTP types, so test descriptions can contain request and
 * response entities, statuses, headers and client errors in XML and JSON.
 */
@Configuration
@ConditionalOnClass({ResponseEntity.class, SpringHandlerInstantiator.class, RestClientResponseException.class})
public class WebJacksonConfig {

    /**
     * Registers serializers, mixins and type aliases of Spring HTTP types.
     *
     * @return test setup module
     */
    @Bean
    TestSetupModule webTestModule() {
        SimpleModule jacksonModule = new SimpleModule();
        jacksonModule.addSerializer(HttpHeaders.class, new HttpHeadersSerializer());
        jacksonModule.setMixInAnnotation(RequestEntity.class, RequestEntityMixin.class);
        jacksonModule.setMixInAnnotation(ResponseEntity.class, ResponseEntityMixin.class);
        jacksonModule.setMixInAnnotation(HttpStatusCode.class, HttpStatusMixin.class);
        jacksonModule.setMixInAnnotation(RestClientResponseException.class, RestClientResponseExceptionMixin.class);
        jacksonModule.setMixInAnnotation(HttpClientErrorException.class, HttpClientErrorExceptionMixin.class);
        jacksonModule.setMixInAnnotation(HttpServerErrorException.class, HttpServerErrorExceptionMixin.class);
        jacksonModule.setMixInAnnotation(HttpMethod.class, HttpMethodMixin.class);
        jacksonModule.setMixInAnnotation(HttpEntity.class, HttpEntityMixin.class);
        TestSetupModule module = new TestSetupModule()
                .addJacksonModule(jacksonModule)
                .addSubTypes(HttpClientErrorException.BadRequest.class, "HttpClientErrorException.BadRequest")
                .addSubTypes(HttpClientErrorException.Unauthorized.class, "HttpClientErrorException.Unauthorized")
                .addSubTypes(HttpClientErrorException.Forbidden.class, "HttpClientErrorException.Forbidden")
                .addSubTypes(HttpClientErrorException.NotFound.class, "HttpClientErrorException.NotFound")
                .addSubTypes(HttpClientErrorException.MethodNotAllowed.class, "HttpClientErrorException.MethodNotAllowed")
                .addSubTypes(HttpClientErrorException.NotAcceptable.class, "HttpClientErrorException.NotAcceptable")
                .addSubTypes(HttpClientErrorException.Conflict.class, "HttpClientErrorException.Conflict")
                .addSubTypes(HttpClientErrorException.Gone.class, "HttpClientErrorException.Gone")
                .addSubTypes(HttpClientErrorException.UnsupportedMediaType.class, "HttpClientErrorException.UnsupportedMediaType")
                .addSubTypes(HttpClientErrorException.UnprocessableEntity.class, "HttpClientErrorException.UnprocessableEntity")
                .addSubTypes(HttpClientErrorException.TooManyRequests.class, "HttpClientErrorException.TooManyRequests")
                .addSubTypes(HttpServerErrorException.InternalServerError.class,
                        "HttpServerErrorException.InternalServerError")
                .addSubTypes(HttpServerErrorException.NotImplemented.class,
                        "HttpServerErrorException.NotImplemented")
                .addSubTypes(HttpServerErrorException.BadGateway.class,
                        "HttpServerErrorException.BadGateway")
                .addSubTypes(HttpServerErrorException.ServiceUnavailable.class,
                        "HttpServerErrorException.ServiceUnavailable")
                .addSubTypes(HttpServerErrorException.GatewayTimeout.class,
                        "HttpServerErrorException.GatewayTimeout")
                .addSubTypes(RequestEntity.class, ResponseEntity.class, HttpMethod.class, HttpEntity.class);
        module = addResourceAliasIfPresent(module, "org.springframework.http.converter.ResourceHttpMessageConverter$1");
        module = addResourceAliasIfPresent(module, "org.springframework.http.converter.ResourceHttpMessageConverter$2");
        return module;
    }

    private static TestSetupModule addResourceAliasIfPresent(TestSetupModule module, String className) {
        try {
            return module.addAlias(Class.forName(className), "Resource");
        } catch (ClassNotFoundException e) {
            return module;
        }
    }
}
