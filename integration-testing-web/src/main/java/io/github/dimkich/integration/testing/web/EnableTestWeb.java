package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.wait.completion.MethodPairAwait;
import io.github.dimkich.integration.testing.web.client.config.TestHttpClientConfig;
import io.github.dimkich.integration.testing.web.config.WebJacksonConfig;
import io.github.dimkich.integration.testing.web.config.WebMockMvcConfig;
import io.github.dimkich.integration.testing.web.config.WebServerConfig;
import io.github.dimkich.integration.testing.web.config.WebTestRestTemplateConfig;
import io.github.dimkich.integration.testing.web.config.WebTestRegistrar;
import io.github.dimkich.integration.testing.web.delivery.WebDeliveryConfig;
import io.github.dimkich.integration.testing.web.openapi.OpenApiConfig;
import io.github.dimkich.integration.testing.web.openapi.SpringErrorDto;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables the web testing subsystem for a test class and declares the clients that call
 * the application under test.
 * <p>
 * Embedded mock servers are started only when they are declared under
 * {@code integration.testing.web.servers}. Without such configuration no server is started, so
 * the annotation can be used for tests that only need clients to the application under test.
 * <p>
 * The {@link #httpClients()} element registers test clients that support ordinary HTTP calls,
 * SSE subscriptions and WebSocket connections. Each declaration becomes an independent client
 * with its own base URL and cookie store, so an application that listens on several ports can be
 * described by one client per port. SSE and WebSocket connections require an embedded servlet
 * environment and publish received events as {@code Sse} and {@code WebSocketMessage} messages.
 * <p>
 * Wait-completion covers both the mock server and the client connections: the library counts every
 * operation that starts in {@code WebServerRuntime.requestStarted()} until the corresponding
 * {@code requestFinished()} call, and waits for every tracked event or frame written by the
 * application under test until the client receives it. When {@code await-handled-frames} is
 * enabled, the library also waits for the application's handling of the frames sent by the test
 * client.
 */
@MethodPairAwait(
        startPointcut = "t.name('io.github.dimkich.integration.testing.web.server.WebServerRuntime')"
                + " && m.name('requestStarted')",
        endPointcut = "t.name('io.github.dimkich.integration.testing.web.server.WebServerRuntime')"
                + " && m.name('requestFinished')")
@Inherited
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@IntegrationTesting
@Import({WebServerConfig.class, WebJacksonConfig.class, WebMockMvcConfig.class,
        WebTestRestTemplateConfig.class, OpenApiConfig.class, TestHttpClientConfig.class,
        WebDeliveryConfig.class, WebTestRegistrar.class})
@TestPropertySource("classpath:web.properties")
public @interface EnableTestWeb {
    /**
     * OpenAPI clients to register for the test.
     *
     * @return API client declarations
     */
    OpenApi[] openApis() default {};

    /**
     * Plain {@code RestTemplate} beans to register for the test.
     *
     * @return REST template declarations
     */
    RestTemplate[] restTemplates() default {};

    /**
     * Declares test HTTP clients for the application under test. Clients support ordinary HTTP
     * calls, SSE subscriptions and WebSocket connections.
     * <p>
     * Every declaration registers a {@code TestHttpClient} bean named by
     * {@link HttpClient#beanName()}. Declarations without an explicit name share the default
     * {@code testHttpClient} name, so more than one unnamed declaration is rejected. Without any
     * declaration no client is enabled and SSE/WebSocket connection elements fail with a clear
     * error.
     *
     * @return client declarations
     */
    HttpClient[] httpClients() default {};

    /**
     * Declares a test HTTP client for the application under test.
     */
    @Target({})
    @Retention(RetentionPolicy.RUNTIME)
    @Documented
    @interface HttpClient {
        /**
         * Name of the {@code TestHttpClient} bean. Use it in the {@code client} attribute of
         * {@code SseConnect} and {@code WebSocketConnect} elements to select the client of a
         * connection.
         *
         * @return client bean name
         */
        String beanName() default "testHttpClient";

        /**
         * Base URL of the application under test.
         * <p>
         * Placeholders are resolved against the test environment. When empty, the client uses
         * {@code http://localhost:${local.server.port}} in an embedded servlet environment and
         * {@code http://localhost} in the {@code MOCK} environment.
         *
         * @return base URL
         */
        String baseUrl() default "";

        /**
         * Name of an {@code ObjectMapper} bean used to serialize and deserialize HTTP, SSE and
         * WebSocket payloads of this client.
         * <p>
         * When empty, the client uses the same mapper as {@code RestTemplate}: unknown properties
         * are ignored and dates are written in ISO format. Beans present in the context are not
         * picked automatically, so the result does not depend on which other beans a test declares.
         *
         * @return ObjectMapper bean name, or empty for the default mapper
         */
        String objectMapperRef() default "";
    }

    /**
     * Declares an OpenAPI client and the beans that serve it.
     */
    @Target({})
    @Retention(RetentionPolicy.RUNTIME)
    @Documented
    @interface OpenApi {
        /**
         * Class that defines the API under test, typically a class generated from the
         * OpenAPI definition. It must have a constructor with a single {@code ApiClient}
         * parameter.
         *
         * @return API class
         */
        Class<?> apiClass();

        /**
         * Type representing the error response body returned by the API.
         * <p>
         * By default, {@link SpringErrorDto} is used to map Spring error responses.
         *
         * @return error response type
         */
        Class<?> errorResponseClass() default SpringErrorDto.class;

        /**
         * Name of the API bean.
         * <p>
         * If empty, the name is derived from {@link #apiClass()}. The {@code ApiClient} bean name
         * is derived from this name as {@code <beanName>_ApiClient}. When
         * {@link #restTemplateBeanName()} is empty, the {@code RestTemplate} bean name is derived
         * as {@code <beanName>_RestTemplate}.
         *
         * @return API bean name
         */
        String beanName() default "";

        /**
         * Name of an existing Spring {@code RestTemplate} bean to use for sending HTTP requests.
         * <p>
         * If empty, a template bound to the test web environment is created automatically.
         *
         * @return REST template bean name
         */
        String restTemplateBeanName() default "";

        /**
         * Base URL for all API calls during the test, e.g.
         * {@code "http://localhost:8080/api/v2"}.
         * <p>
         * Placeholders are resolved against the test environment when the client is created,
         * so {@code ${local.server.port}} can be used: the embedded server port is published
         * only after the server starts. The value is passed to the generated {@code ApiClient},
         * which expects an absolute URL. When empty, the base URL of the application under test
         * is used: {@code http://localhost:${local.server.port}} in an embedded servlet
         * environment and {@code http://localhost} in the {@code MOCK} environment.
         *
         * @return base URL
         */
        String basePath() default "";
    }

    /**
     * Declares a {@code RestTemplate} bean bound to the test web environment.
     */
    @Target({})
    @Retention(RetentionPolicy.RUNTIME)
    @Documented
    @interface RestTemplate {
        /**
         * Name of the {@code RestTemplate} bean; {@code testRestTemplate} when omitted.
         *
         * @return bean name
         */
        String beanName() default "testRestTemplate";

        /**
         * Base URL used to resolve relative request URLs, e.g. {@code "http://localhost:8080"}.
         * <p>
         * Placeholders are resolved against the test environment when a request is sent, so
         * {@code ${local.server.port}} can be used: the embedded server port is published only
         * after the server starts. When empty, the base URL of the application under test is
         * used: {@code http://localhost:${local.server.port}} in an embedded servlet environment
         * and {@code http://localhost} in the {@code MOCK} environment.
         *
         * @return base URL
         */
        String basePath() default "";
    }
}
