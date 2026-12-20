# Web module

The module starts embedded HTTP servers for tests. Through them an application can be exercised
over a real loopback network: HTTP requests, Server-Sent Events and WebSocket.

## Enabling

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing.web</groupId>
    <artifactId>integration-testing-web</artifactId>
    <scope>test</scope>
</dependency>
```

The module works on Spring Boot 3.0–4.2. On Boot 4 `@AutoConfigureMockMvc` requires
`spring-boot-starter-webmvc-test`: the annotation and `MockMvcBuilderCustomizer` moved to
`org.springframework.boot.webmvc.test.autoconfigure`. `RestTemplateCustomizer` lives in
`org.springframework.boot.restclient` on Boot 4 (artifact `spring-boot-restclient`), and
`spring-boot-starter-web` is replaced by `spring-boot-starter-webmvc`.

```java
@EnableTestWeb
@SpringBootTest
public class MyWebTest {
    @Autowired
    DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("my-web-test.xml");
    }
}
```

`@EnableTestWeb` waits for the work of mock servers and client connections before assertions and
publishes the actual server addresses into the environment:

```text
integration.testing.web.servers.<server>.port
integration.testing.web.servers.<server>.url
```

The application can therefore reference the address through a placeholder:

```yaml
external:
  billing-service:
    base-url: "${integration.testing.web.servers.billingGateway.url}"
```

## Clients for the application under test

`@EnableTestWeb` can register clients that call the application under test:

```java
@EnableTestWeb(
        openApis = {
                @EnableTestWeb.OpenApi(
                        apiClass = MarketDataApi.class,
                        beanName = "marketData",
                        basePath = "http://localhost:${local.server.port}/api/v2",
                        errorResponseClass = ApiErrorDto.class)
        },
        restTemplates = @EnableTestWeb.RestTemplate(
                beanName = "mockRestTemplate",
                basePath = "http://localhost:${local.server.port}")
)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public class MyApiTest {
}
```

`openApis` configures a client generated from OpenAPI. Each declaration registers the API bean
(`beanName`), its `ApiClient` and a `RestTemplate`. If `beanName` is empty, the API bean name is
derived from the class name (first letter lower-cased). Helper beans are named
`<beanName>_ApiClient` and `<beanName>_RestTemplate`. `basePath` is passed to the `ApiClient`, and
`errorResponseClass` sets the error body type for methods that return `ResponseEntity`
(`SpringErrorDto` by default); other methods receive an exception.
`restTemplateBeanName` points to an existing `RestTemplate` instead of creating a new one. The API
class must have a constructor with a single `ApiClient` parameter. If `basePath` is empty, the test
application address is used (`http://localhost:${local.server.port}` in an embedded environment and
`http://localhost` in `MOCK`); the generated `ApiClient` requires an absolute URL.

`basePath` may contain placeholders, including `${local.server.port}`: the OpenAPI value is
resolved when the client is created, and the `RestTemplate` value is resolved when a request is
sent, so both are resolved after the embedded server starts.

`restTemplates` registers a plain `RestTemplate` with the specified name; the bean is named
`testRestTemplate` by default. `basePath` is used to resolve relative URLs; when it is empty,
relative URLs are resolved from the test application address
(`http://localhost:${local.server.port}` in an embedded environment and `http://localhost` in
`MOCK`).

All `RestTemplateCustomizer` beans from the test context are applied to the created `RestTemplate`s,
so they can add authorization, logging and other cross-cutting headers. On Boot 4 the interface
lives in `org.springframework.boot.restclient`. In an embedded environment every HTTP method
including `PATCH` is supported.

In the `MOCK` environment client requests go through `MockMvc`, so `@AutoConfigureMockMvc` is
required; `multipart/form-data` is supported. In `RANDOM_PORT` and `DEFINED_PORT` the clients send
real HTTP requests.

### Excluding fields from comparison

Headers and body fields that depend on the transport or the current time are excluded with
`excluded-fields`:

```yaml
integration:
  testing:
    web:
      excluded-fields:
        headers:
          - Date
          - Content-Length
        body:
          - generatedAt
```

The setting applies to HTTP exchange:

- in HTTP responses of test clients (`TestHttpClient`, and `RestTemplate` or OpenAPI clients created
  by `@EnableTestWeb`) the listed headers and body fields are excluded;
- in HTTP mock servers the excluded headers and body fields do not participate in stub matching;
- SSE and WebSocket payloads are not filtered by this setting.

Header names are matched case-insensitively; `body` values are dot-separated field paths. Response
headers are serialized in an order that does not depend on the transport, so `MOCK` and a real
server produce the same result. For responses with an error status the headers are cleaned; the
exception body is not filtered.

Settings are inherited from `integration.testing.web` to a server, an endpoint and a method
override. Sets are merged, so a narrower level only adds exclusions:

```yaml
integration:
  testing:
    web:
      servers:
        default:
          http:
            - path: /api/orders
              excluded-fields:
                body: [revision]
              methods:
                PATCH:
                  excluded-fields:
                    body: [updatedAt]
```

Endpoint and method exclusions apply to HTTP mock servers; global settings apply to all web clients
and mock servers. An external `RestTemplate` passed through `restTemplateBeanName` is configured by
the test itself.

### Clients to the application: `@EnableTestWeb.HttpClient`

Clients cover HTTP, SSE and WebSocket calls to the application under test. A test can declare
several clients, for example when the application listens on several ports:

```java
@EnableTestWeb(httpClients = {
        @EnableTestWeb.HttpClient,
        @EnableTestWeb.HttpClient(beanName = "admin",
                baseUrl = "http://localhost:${local.server.port}/admin/")
})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class MyTest {
}
```

Every declaration registers a `TestHttpClient` bean named by `beanName`; the default name is
`testHttpClient`. Two declarations with the same name are rejected. Each client has its own
`baseUrl` and its own cookie store, so sessions of different clients do not mix. Without declared
`httpClients` the `testHttpClient` bean still exists but is disabled: HTTP calls and
`SseConnect` / `WebSocketConnect` fail with a hint to declare a client. Clients are not needed for
tests that only use mock servers.

Every `TestHttpClient` bean mirrors `RestTemplate.exchange`: a request is described by a
`RequestEntity` or `HttpEntity` and the response comes back as a `ResponseEntity`.
`Multipart/form-data` and `application/x-www-form-urlencoded` bodies are serialized by Spring
converters; no manual boundary or encoding work is needed.

The default `baseUrl` is `http://localhost:${local.server.port}` (`http://localhost` in `MOCK`);
set it explicitly for an external application or another port. All requests of one client share a
cookie store: a single login request is enough to send the cookie with HTTP calls, SSE
subscriptions and WebSocket handshakes of that client. Stored cookies can be cleared with
`clearCookies()`.

A leading `/` in a request URL replaces the path of `baseUrl` instead of appending to it. To keep a
prefix such as `/admin/`, use request paths without a leading `/`.

Statuses `4xx` and `5xx` throw an exception, as with `RestTemplate`; the response body and headers
are available in the exception. Both `4xx` and `5xx` exception subtypes are restored from expected
XML by `statusCode`, `responseHeaders` and `message`.

In the `MOCK` environment HTTP requests go through `MockMvc` (`@AutoConfigureMockMvc` is required).
SSE and WebSocket need a real server (`RANDOM_PORT` or `DEFINED_PORT`); in `MOCK` they fail with a
clear error.

Cross-cutting headers (for example authorization) are added by a `TestHttpClientCustomizer` bean.
When headers do not depend on the request, the `headers(...)` factory is enough:

```java
@Bean
TestHttpClientCustomizer authCustomizer() {
    return TestHttpClientCustomizer.headers(headers -> headers.setBearerAuth(currentToken()));
}
```

The full callback receives the client, the HTTP method and the resolved absolute URI, for example to
use a token of the client or to sign the request:

```java
@Bean
TestHttpClientCustomizer authCustomizer() {
    return (client, method, uri, headers) -> {
        headers.setBearerAuth(tokenOf(client.getName()));
        headers.set("X-Signature", sign(method, uri));
    };
}
```

For SSE subscriptions and WebSocket handshakes the method is always `GET`.

### Client mapper

JSON bodies of HTTP requests, SSE data and WebSocket payloads are converted by one mapper per
client. By default, it behaves like the mapper of `RestTemplate`: unknown properties are ignored and
dates are written in ISO format. Mappers declared in the test context are not picked implicitly, so
the result does not depend on other beans of the context.

A custom mapper is selected explicitly through `objectMapperRef` in the client declaration:

```java
@EnableTestWeb(httpClients =
        @EnableTestWeb.HttpClient(objectMapperRef = "clientMapper"))
```

This is not the same as `object-mapper-ref` in the endpoint `request`/`response` configuration:
that one controls the serialization of stub requests and responses.

The client mapper can be adjusted by a separate `TestHttpClientMapperCustomizer` bean. It is called
once when the client is created, after `objectMapperRef` has been resolved; customizers are applied
in bean order. The mapper may be a shared context bean, so change settings on a copy:

```java
@Bean
TestHttpClientMapperCustomizer mapperCustomizer() {
    return mapper -> mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
}
```

SSE and WebSocket connections are declared by init elements and described by ordinary requests:

```xml
<init type="SseConnect" connection="events">
    <request>
        <url>/event/subscribe</url>
        <method>GET</method>
    </request>
    <dataType>EventDto</dataType>
</init>

<init type="WebSocketConnect" client="admin" connection="chat">
    <request>
        <url>/ws/chat</url>
        <method>GET</method>
    </request>
    <dataType>ChatMessage</dataType>
</init>
```

The `client` attribute selects the client that opens the connection. It can be omitted only when a
single client is declared; with several clients an init without the attribute fails and lists the
available names. When `connection` is omitted, the name `default` is used. An init without
`request` does not open a connection: with `connection` it closes only that connection, and without
`connection` it closes all connections of the transport (`<init type="SseConnect"/>` or
`<init type="WebSocketConnect"/>`). The optional `<connectTimeout>` element overrides the
client-wide `connect-timeout` for this connection; the value is an ISO-8601 duration, for example
`PT1S`.

Received events and frames are asserted with ordinary outbound messages:

```xml
<outboundMessage type="Sse" connection="events" url="/event/subscribe">
    <event>notification</event>
    <id>1</id>
    <data type="EventDto">...</data>
</outboundMessage>

<outboundMessage type="WebSocketMessage" connection="chat" url="/ws/chat">
    <frameType>TEXT</frameType>
    <payload type="ChatMessage">
        <text>echo</text>
    </payload>
</outboundMessage>
```

In an outbound message `url` must match the `url` from the client connection init or the `path` of
the mock server endpoint: the library does not normalize the value.

A frame is sent into the application by an inbound message:

```xml
<inboundMessage type="WebSocketMessage" connection="chat" url="/ws/chat">
    <frameType>TEXT</frameType>
    <expectResponse>true</expectResponse>
    <payload type="ChatMessage">
        <text>hello</text>
    </payload>
</inboundMessage>
```

`expectResponse` makes the wait-completion loop wait for a response frame from the application. It
is intended for request/response scenarios: for Spring WebSocket endpoints the library waits for the
outgoing frame without it, while for native endpoints `expectResponse` is the main way to wait for a
response.

A repeated init with the same `connection` and the same `client` closes the previous connection and
opens a new one. The same connection name for another client is an error: always for SSE, and for
WebSocket while the connection is open. A declaration without `request` closes one named connection
when `connection` is specified, or all connections of the transport when it is omitted.

Open connections are kept in the initialization state. A declaration in a container applies to the
whole subtree, in a `Case` it applies to all its `Part` elements, and in a `Part` it accumulates
until the end of the case. A `Part` without a new declaration keeps the connections of previous
parts open. When the next `Case` has no declaration, connections are closed and the delivery state
is cleared. If a connection is declared in a container, an empty `<init type="SseConnect"/>` in a
`Case` closes it in that case, and the next case restores the connection. The same container
declaration with `applyTo="TestCase"` does not reopen a live connection; declare the connection in
the case itself when a fresh connection is required for every case. SSE and WebSocket have
independent state: closing one transport does not affect the other.

Several client WebSocket connections to one endpoint do not affect each other: frames of one
connection do not complete the wait of another, and frames received after the connection is closed
are ignored.

SSE events recorded without an open subscription or received after the subscription is closed and
its state is cleared are not checked. A Part does not finish before the event becomes available for
comparison.

`dataType` defines the payload type used for comparison on client connections. The class name is
resolved through the registered test types, so short names (`EventDto`, `ChatMessage`) are accepted.
Without `dataType` SSE data stays a string and WebSocket frames stay a string or `byte[]`.

Client connection names must not clash with mock server names: the `connection` attribute is used
by both.

Client settings are configured with properties (the example shows the defaults):

```yaml
integration:
  testing:
    web:
      client:
        request-timeout: 30s
        connect-timeout: 5s
        first-frame-timeout: 250ms
        delivery-timeout: 10s
        await-handled-frames: true
```

`request-timeout` limits an ordinary HTTP request, `connect-timeout` limits an SSE subscription,
the WebSocket handshake and sending a WebSocket frame, and `delivery-timeout` limits waiting for
events and frames written by the application, including the handling of frames sent by the test.
A connection declaration can override `connect-timeout` with its own `connectTimeout` element; see
the init elements above.

`first-frame-timeout` limits the wait for WebSocket readiness after the handshake. For Spring
WebSocket the client waits until the application has completed connection setup and sent the initial
frames. Native endpoints have no readiness signal, so the client waits for `first-frame-timeout`
(unless the connection closes earlier). The timeout is not an error: an endpoint without an initial
frame simply continues. A value of `0` disables this wait. If the application takes long to set up a
connection, increase the timeout: otherwise the client misses the readiness signal and automatic
handling wait is not enabled for that connection.

`await-handled-frames` controls waiting for frames sent by the test through a client connection. The
wait is enabled by default: the next Part starts when the frame handler returns. The wait works for
Spring WebSocket endpoints whose readiness signal the client has received; it does not apply to
native endpoints (such as `@ServerEndpoint`). Frames sent through the mock server are not covered by
this property: the mock waits only for the frame write, and processing on the application side is
described by wait annotations. Disable the property when the handler delegates work to an executor
and the handler return is not a barrier.

## Configuration

```yaml
integration:
  testing:
    web:
      max-content-length: 1MB
      servers:
        default:
          http:
            - path: /api/v1/charge
              request:
                type: json
                target-class: com.example.dto.ChargeRequest
              response:
                type: json
              methods:
                POST:
                  response:
                    type: json
          websockets:
            - path: /api/ws/chat
              request:
                type: json
                target-class: com.example.dto.ChatMessage
              response:
                type: json
          sse:
            - path: /api/stream/quotes
              response:
                type: json

        billingGateway:
          ssl: true
```

A server is started only when `integration.testing.web.servers.<name>` is explicitly configured.
A server is declared by any property under its name: an `http`, `websockets` or `sse` section or
an `ssl`/`host`/`port` field is enough, no separate marker is needed. There is no implicit `default`
server: without a declaration no server is started. This makes `@EnableTestWeb` usable in tests
that only need clients for the application under test: in the `MOCK` environment they work
through `MockMvc` without a mock server.

`port` defaults to `0`: the operating system chooses a free port. The actual port is published as
`integration.testing.web.servers.<name>.port` and the address as
`integration.testing.web.servers.<name>.url`. To bind a fixed port, set `port` explicitly. The `url`
field in the server configuration is filled by the framework; do not set it.

Global `integration.testing.web.host` and `integration.testing.web.ssl` values are defaults for all
servers (`localhost` and `false` by default); a server can override them. `port` is configured per
server only. Duplicate endpoint paths and invalid serde settings are rejected when the context
starts.

With `ssl: true` a mock server uses a self-signed certificate for its `host`, and its `url` starts
with `https://`. Test clients trust that certificate. If the application under test itself calls
the mock server over HTTPS, the application has to trust the certificate.

The global `integration.testing.web.max-content-length` sets the maximum HTTP request body size
accepted by a mock server (default `1MB`). The value uses the `DataSize` format (for example `1MB`
or `4KB`) and is global only: there is no per-server property. A larger request is rejected with
`413 Request Entity Too Large` before stub matching. WebSocket frames are not limited by this
value.

Endpoints are listed as a list; the path is defined by the `path` field. An HTTP endpoint can define
`methods` — overrides for one HTTP method; omitted `request`, `response` and `excluded-fields` are
inherited from the endpoint.

`request` describes reading an incoming request, `response` describes writing the response. For
WebSocket, `request` defines parsing of frames the application sends to the mock server, and
`response` defines serialization of frames the mock sends to the application. For SSE only
`response` is configured. When the format is not set explicitly, it is derived from the
`Content-Type` header:

| `Content-Type`                                                                 | Format            |
|--------------------------------------------------------------------------------|-------------------|
| `application/json`, `text/json`, `*+json`                                      | `json`            |
| `application/xml`, `text/xml`, `*+xml`                                         | `xml`             |
| `application/yaml`, `application/x-yaml`, `text/yaml`, `text/x-yaml`, `*+yaml` | `yaml`            |
| `application/x-www-form-urlencoded`                                            | `form-urlencoded` |
| `application/octet-stream`                                                     | `bytes`           |
| other `text/*`                                                                 | `string`          |

`Content-Type` parameters such as `charset` are ignored.

Explicit `type`/`bean-ref` always win. When `target-class` is omitted, the request type is taken
from the body declared in the stub (`<body type="...">`). For a request body to be matched against a
stub at all, the HTTP endpoint must be declared in the server configuration, even when its `request`
section is empty. An unrecognized `Content-Type` requires an explicit format.

For a response the format is derived from the `Content-Type` of the stub response headers when
`response.type` is not set. If the response has a body and neither `response.type` nor a recognized
`Content-Type` is set, the server finishes the request with `500`.

`json`, `xml` and `yaml` work without a separate mapper bean: a standard mapper is created on
first use. A custom mapper can be provided through `object-mapper-ref`.

### form-urlencoded

The `form-urlencoded` format reads a body as a set of parameters. Repeated parameters are kept in
`LinkedMultiValueMapStringString`:

```xml
<body type="LinkedMultiValueMapStringString">
    <amount>100.00</amount>
    <tag>a</tag>
    <tag>b</tag>
</body>
```

When the body is declared as a POJO, parameters are bound to its properties. `@JsonProperty`,
`BigDecimal`, enums and dot-separated nested names are supported. For requests with dynamic
fields (for example, a signature), a test DTO annotated with
`@JsonIgnoreProperties(ignoreUnknown = true)` can describe only the significant fields:

```xml
<body type="ChargeRequest">
    <amount type="BigDecimal">100.00</amount>
    <currency>USD</currency>
</body>
```

The encoding is UTF-8. Values are encoded and decoded according to
`application/x-www-form-urlencoded` (`+` for a space, percent-encoding).

## HTTP stubs

```xml
<webStubCall name="default">
    <request>
        <url>/api/v1/charge</url>
        <method>POST</method>
        <headers>
            <Authorization>Bearer secret-token</Authorization>
        </headers>
        <body type="ChargeRequestDto">
            <amount type="BigDecimal">100.00</amount>
            <currency>USD</currency>
        </body>
    </request>
    <response status="503">
        <body>Temporary Unavailable</body>
    </response>
    <response fault="CONNECTION_RESET"/>
    <response status="200">
        <body type="ChargeResponseDto">
            <transactionId>tx-777</transactionId>
            <status>SUCCESS</status>
        </body>
    </response>
</webStubCall>
```

The `name` attribute selects the server the stub belongs to. Without the attribute the stub
applies to any server. `anyArgs="true"` disables `<request>` matching: the stub matches any request
on the selected server.

A `webStubCall` can be declared in a container and in a specific test. Stubs apply to nested tests,
and a stub declared deeper overrides the parent one. Unused stubs are removed from leaf tests
(`Part` or `Case` without parts) in the same way as `<stubCall>`.

Stubs with an exact path are checked before fallback stubs: AntPath patterns, stubs without `url`
and stubs without `<request>`. Within one group, a stub declared deeper wins; at the same level the
earlier declaration wins.

Omitted request parts are not checked: without `method` any method matches, without `headers` and
`body` any headers and body match. `url` is compared by path, and query parameters from `url` are
compared separately. For headers and query parameters every configured value must be present among
the actual values; extra actual values do not prevent a match. Headers and body fields excluded
through `excluded-fields` do not participate in matching.

The request body is compared after deserialization, so the HTTP endpoint must be declared in the
server configuration. If the endpoint is not declared or the `Content-Type` is not recognized, the
request finishes with `500`. If the body cannot be parsed with the configured format or does not
match, the stub does not match and `404` is returned; a mismatch between the declared body type and
`target-class` produces `500`.

Responses are declared with `response` elements and consumed in order; after the last one the
queue starts again. With `repeatLast="true"` the last response repeats indefinitely. A stub must
have at least one `response`. When `status` is omitted, `200` is returned. A connection break is set
by the `fault` attribute (`CONNECTION_RESET` or `DROP_CONNECTION`). A single `response` cannot
define both `fault` and `status`/`headers`/`body`.

```xml
<webStubCall name="default" repeatLast="true">
    <request>
        <url>/api/retry</url>
        <method>GET</method>
    </request>
    <response status="503">
        <body>Temporary Unavailable</body>
    </response>
    <response status="200">
        <body>ok</body>
    </response>
</webStubCall>
```

Omitted parts of `<request>` already act as wildcards: an omitted field is not checked, and
`anyArgs="true"` ignores the whole `<request>`.

When no stub matches, the mock server returns `404`. HTTP requests to the mock server are not
published as outbound messages: the application response and its state are checked instead.

## Wait completion

`@EnableTestWeb` binds waiting to the work of mock servers and client connections. An HTTP request,
a WebSocket frame and an SSE chunk of the mock server are considered active until the mock has
finished writing. A test therefore never runs its assertions before the mock has written the data.

For client SSE/WebSocket connections, the library waits for events the application has already
written out of the box: it tracks events with ids sent through Spring MVC and frames sent through
Spring WebSocket automatically. It tracks every client WebSocket session separately: a frame the
application sends to the session of one connection completes only that connection, and frames of
other connections on the same path do not affect it. The library does not wait for frames sent to
sessions the test did not open. For SSE, it waits for events with ids recorded while a subscription
stays open; after the subscription closes or the test clears its state, the library drops late
events. For SSE servers other than Spring MVC, events without ids and native WebSocket endpoints,
annotations on the application side describe the wait.

Processing of inbound frames sent by the test through a client connection is tracked by the library
itself: the next Part starts when the frame handler returns. A frame is still considered handled
when the handler throws, so the wait does not hang. A test therefore needs no custom polling of the
application state after it sends a frame. The handler return does not cover work that the handler
passed to an executor; such work still requires wait annotations such as `@QueueLikeAwait` for a queue
or `@MethodPairAwait` for a method pair. Frames sent through the mock server are not tracked this
way: the mock waits only for the frame write, and processing on the application side is described by
the same annotations as for SSE.

When `delivery-timeout` is exceeded, the test fails with `SSE delivery timeout`,
`WebSocket delivery timeout` or `WebSocket handling timeout` and diagnostics: a list of missing
events/frames or counters of sent and handled frames.

The mock cannot know when the application has read an SSE event: the protocol has no delivery
confirmation. Processing on the application side is described by wait annotations; for SSE
a `@MethodCountingAwait` whose pointcut selects the handler method is enough:

```java
@MethodCountingAwait(pointcut = "t.name('com.app.SseEventListener') && m.name('onEvent')")
public class SseEventListener {
    void onEvent(Event event) {
        ...
    }
}
```

After the event is sent, the test waits for `onEvent` to return; the cascade then continues in the
database, Kafka and Redis. `@MethodPairAwait` for the "sent/processed" pair is not needed.

## SSE

```xml
<inboundMessage type="Sse" connection="default" url="/api/stream/quotes">
    <event>quote</event>
    <id>1</id>
    <data type="Quote">
        <symbol>BTCUSD</symbol>
        <price type="BigDecimal">100.00</price>
    </data>
</inboundMessage>
```

An `Sse` message is sent into the application only through a mock server: `connection` is the mock
server name from the configuration, `url` is the SSE endpoint path. An event can contain `event`,
`id`, `data` and `comment`; any of the fields may be omitted. `data` and `comment` support
multi-line values. The `data` format is configured in the SSE endpoint `response`. The application
must have an open subscription to that endpoint; otherwise the test receives an error.

Events received by a client subscription are asserted with `<outboundMessage type="Sse">`. There
`connection` is the connection name from `SseConnect`, and `url` must match the `url` from the init.

## WebSocket

```xml
<inboundMessage type="WebSocketMessage" connection="default" url="/api/ws/chat">
    <frameType>TEXT</frameType>
    <payload type="ChatMessage">
        <text>world</text>
    </payload>
</inboundMessage>
```

`connection` is a mock server name or a client connection name. When a client connection name is
used, the test sends the frame through that connection; when a mock server name is used, the mock
server sends it. The connection must be open, otherwise the test receives an error. `frameType` is
`TEXT` or `BINARY`; when omitted, `byte[]` and `ByteBuffer` are treated as `BINARY`, everything else
as `TEXT`. For a client connection `expectResponse` makes the wait complete only after a response
frame; for a frame sent through the mock server the attribute has no effect.

The WebSocket subprotocol is set with the `Sec-WebSocket-Protocol` header in the `request` of a
`WebSocketConnect` init element.

Frames sent by the application are asserted with `<outboundMessage>` of type `WebSocketMessage`.
Frames the application sends into a mock server also appear in outbound messages; in that case
`connection` is the mock server name.

## Current limitations

- The test sends a WebSocket frame as a single fragment; fragmented frames from the application are
  assembled automatically.
- The SSE and WebSocket clients work only in `RANDOM_PORT` and `DEFINED_PORT`: `MOCK` cannot stream.
- The mock server uses HTTP/1.1 and does not parse `multipart` or compressed bodies: pass them as
  `bytes` or `string`.
- An SSE mock endpoint accepts only `GET`; a WebSocket endpoint accepts only a request with the
  `Upgrade` header.
- WS/SSE paths are exact; HTTP paths support AntPath patterns.
- The mock server accepts WebSocket frames up to 64 KB.
- For client WebSocket connections to the application only sessions opened by the test are tracked:
  frames from other sessions do not appear in outbound messages. Frames the application sends into
  a mock server are tracked regardless of whether the test opened a connection.
- Transport-managed headers (`Host`, `Content-Length`, `Connection` and similar) are ignored when a
  test client sends a request in an embedded environment.
