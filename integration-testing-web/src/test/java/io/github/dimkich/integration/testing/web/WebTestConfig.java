package io.github.dimkich.integration.testing.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizers;
import io.github.dimkich.integration.testing.web.client.HttpTestClient;
import io.github.dimkich.integration.testing.web.client.SseTestClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClientCustomizer;
import io.github.dimkich.integration.testing.web.client.WsTestClient;
import io.github.dimkich.integration.testing.web.dto.ChargeRequest;
import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import io.github.dimkich.integration.testing.web.dto.FormAddress;
import io.github.dimkich.integration.testing.web.dto.FormOrder;
import io.github.dimkich.integration.testing.web.dto.FormProfile;
import io.github.dimkich.integration.testing.web.dto.HttpTestResult;
import io.github.dimkich.integration.testing.web.dto.SseReceivedEvent;
import io.github.dimkich.integration.testing.web.miniapp.MiniRestClient;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestTemplate;

/**
 * Beans of the web module test application. {@link WebServerManager} is registered
 * programmatically by the web module post-processor, so the Spring injection inspection cannot
 * see it and reports a false positive here.
 */
@Configuration
@Import(WebProbeConfig.class)
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
public class WebTestConfig {
    @Bean
    ObjectMapper objectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }

    @Bean
    TestSetupModule webTestSetupModule() {
        return new TestSetupModule()
                .addSubTypes(ChargeRequest.class, ChargeResponse.class, ChatMessage.class,
                        HttpTestResult.class, SseReceivedEvent.class, FormOrder.class, FormAddress.class,
                        FormProfile.class)
                .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())
                .addExceptionMessageNormalizer(ExceptionMessageNormalizers.springHttp());
    }

    @Bean
    UrlHolder urlHolder(@Value("${integration.testing.web.servers.default.url}") String url) {
        return new UrlHolder(url);
    }

    @Bean
    MiniRestClient miniRestClient(@Qualifier("miniRestTemplate") RestTemplate restTemplate) {
        return new MiniRestClient(restTemplate);
    }

    @Bean
    HttpTestClient httpClient(WebServerManager manager, ObjectMapper objectMapper) {
        return new HttpTestClient(manager, objectMapper);
    }

    @Bean
    WsTestClient wsClient(WebServerManager manager) {
        return new WsTestClient(manager);
    }

    @Bean
    SseTestClient sseClient(WebServerManager manager) {
        return new SseTestClient(manager);
    }

    @Bean
    TestHttpClientCustomizer tokenCustomizer() {
        return (client, method, uri, headers) ->
                headers.set(HttpHeaders.AUTHORIZATION, "Bearer token-" + client.getName());
    }

    @Bean
    RestTemplate externalRestTemplate() {
        return new RestTemplate();
    }
}
