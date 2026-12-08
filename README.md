# Integration Testing

Integration Testing is a framework for writing and maintaining integration tests for Spring Boot
applications. Test scenarios are declared in XML files, so adding a case does not require
recompiling Java code. The framework controls the test environment: PostgreSQL and Redis state, S3
object storage, Kafka messages, HTTP/SSE/WebSocket endpoints, time and asynchronous processing.

## Features

- **Declarative scenarios**: a `Container` → `Case` → `Part` hierarchy, with steps as bean/method
  calls or inbound messages.
- **Storage tracking and diff** for PostgreSQL, Redis, S3 and Kafka: only changed data is compared.
- **Wait-Completion**: five strategies for waiting until asynchronous work finishes.
- **Time control**: `@MockJavaTime` for the Java Time API across the JVM.
- **Stubs**: beans, constructors and static methods, including recording of real calls.
- **Mock servers** for HTTP, SSE and WebSocket, plus clients for the application under test.
- **IntelliJ IDEA plugin** with visual diff and Live Coding.

## Requirements

- JDK 17 or newer.
- Spring Boot 3.0–4.2. Spring Boot 2 is not supported.

## Compatibility

| Spring Boot | Playtika Testcontainers |
|-------------|-------------------------|
| 3.0.X       | 3.0.X                   |
| 3.1.X       | 3.0.X                   |
| 3.2.X       | 3.1.X                   |
| 3.3.X       | 3.1.X                   |
| 3.4.X       | 3.1.X                   |
| 3.5.X       | 3.1.X                   |
| 4.0.X       | 4.0.X                   |
| 4.1.X       | 4.1.X                   |
| 4.2.X       | 4.1.X                   |

The artifact is built against Spring Boot 3.1.12 and works on every line above; no dependency
version pins are required. Spring Cloud is not a dependency.

Containers are declared in the ordinary local Spring Boot configuration (`application*.yml`,
local `spring.config.import`, test properties). A pre-Spring probe starts them before the
application context, so remote config sources such as Vault or a config server can already use
their endpoints. Bootstrap configuration and `bootstrap.yml` are not supported.

## Modules

| Artifact                         | GroupId                                            | Purpose                                                                  |
|----------------------------------|----------------------------------------------------|--------------------------------------------------------------------------|
| `integration-testing`            | `io.github.dimkich.integration.testing`            | Core: test hierarchy, storage diff, wait-completion, stubs, time mocking |
| `integration-testing-postgresql` | `io.github.dimkich.integration.testing.postgresql` | PostgreSQL storage tracking and DBUnit datasets                          |
| `integration-testing-redis`      | `io.github.dimkich.integration.testing.redis`      | Redis data types, pub/sub messages and TTL                               |
| `integration-testing-kafka`      | `io.github.dimkich.integration.testing.kafka`      | Kafka records, headers and in-flight tracking                            |
| `integration-testing-s3`         | `io.github.dimkich.integration.testing.s3`         | S3-compatible object storage and content diff                            |
| `integration-testing-web`        | `io.github.dimkich.integration.testing.web`        | HTTP, SSE and WebSocket mock servers and clients                         |

Add the core artifact and the modules you need.

## Getting started

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing</groupId>
    <artifactId>integration-testing</artifactId>
    <version>0.4.0</version>
    <scope>test</scope>
</dependency>
```

Annotate a `@SpringBootTest` class with `@IntegrationTesting` and build dynamic tests from a file:

```java
@IntegrationTesting
@SpringBootTest
public class GreetingIntegrationTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    public GreetingIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() throws Exception {
        return dynamicTestBuilder.build("tests/greeting.xml");
    }
}
```

See the [Quick Start](docs/en/Quick-Start.md) for the complete five-minute guide.

## Documentation

- [English documentation](docs/en/README.md)
- [Russian documentation](docs/ru/README.md)
- [IntelliJ IDEA plugin](docs/en/IDEA-Plugin.md)

## License

[MIT](LICENSE)
