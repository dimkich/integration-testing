# Migrating to 0.4.0

Version 0.4.0 removes Spring Cloud bootstrap support. Containers are now started by a pre-Spring
probe from the ordinary local configuration.

## Removed

* The `spring-cloud-starter-bootstrap` dependency and the Spring Cloud BOM.
* Reading `bootstrap.yml`, `bootstrap-<profile>.yml` and `bootstrap-test.yml`.
* Module bootstrap configurations (`*ContainerBootstrapConfig`).
* The second Spring context created for bootstrap.
* The `@MockJavaTime#dockerImages` attribute: libfaketime is now enabled per container.
* The `StubInit` initialization (in 0.3.x — `MockInit` / `mockInit`): stub result and response
  counters are now reset automatically at the start of every `Case`.
* The `BeanInit` initialization: replaced by declarative `<before>` and `<after>` hooks directly on
  a `<test>` element (see below). `Test.Type` was renamed to `Test.Scope` and extended with
  `TestLeaf`, supported by both hooks and initializations through `applyTo`.

## What to Move

Move container declarations from `bootstrap*.yml` to the ordinary local configuration:

* `bootstrap.yml` → `application.yml`;
* `bootstrap-<profile>.yml` → `application-<profile>.yml`;
* `bootstrap-test.yml` → `application-test.yml`.

The content of the `integration.testing.<module>.connections.*` blocks does not change. For
example, this:

```yaml
# bootstrap-test.yml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

becomes this:

```yaml
# application-test.yml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

`@EnableTestPostgreSQL`, `@EnableTestRedis`, `@EnableTestKafka`, `@EnableTestS3` and
`@EnableTestZookeeper` still enable the containers. Without the annotation, containers do not
start.

### Time in Containers

The `@MockJavaTime(dockerImages = ...)` attribute has been removed. Enable libfaketime in the
container block of the connection:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          container:
            faketime: true
```

The flag is incompatible with `reuse-container`: a reused container cannot share the IPC
namespace of a newly started `libfaketime-server`.

### Key-Value Initialization

The `clear` attribute of `KeyValueStorageInit` has been removed. A declaration now describes the
complete content of the storage, like `S3StorageInit` and `SqlStorageInit`:

* a container or `Case` removes entries absent from the declaration and loads the declared `map`;
* a `Part` only adds new or changed entries of that part;
* an empty `<init type="KeyValueStorageInit" name="..."/>` declaration declares the storage empty.

Remove `clear="true"` from test XML: the behavior does not change. The former `clear="false"`
mode (load data without clearing) is gone: at a case boundary the storage is always restored to
the declared state.

### SSE and WebSocket Initialization

The `clear` attribute of `SseConnect` and `WebSocketConnect` has been removed, and both declarations
now keep the state of open connections:

* `<init type="SseConnect"/>` / `<init type="WebSocketConnect"/>` close all connections of their
  transport;
* `<init ...><connection>name</connection></init>` without `<request>` closes only that connection;
* `<init ...><request>...</request></init>` opens or replaces the named connection.

Remove `clear="false"` from declarations with a request. The root
`<init type="SseConnect" clear="true"/>` (and the equivalent `WebSocketConnect`) can be removed: a
connection opened in a `Case` is closed automatically when the next `Case` has no such declaration.
To close all connections in the middle of a case or in a `Part`, keep an empty
`<init type="SseConnect"/>` / `<init type="WebSocketConnect"/>`.

### Removal of `InitSetup.isStateful()`

`InitSetup.isStateful()` and the stateless mode have been removed. Every setup keeps state: a
declaration without `applyTo` is attached to the test that declares it and is inherited by its
subtree. If a setup implementation previously returned `false` and had to run for every `Case` or
`Part`, remove the override and specify the required scope with `applyTo` in XML (for example,
`<init ... applyTo="TestCase"/>`).

### Stub Reset

Remove `<init type="StubInit" .../>`, `<init type="MockInit" .../>` and
`<init type="mockInit" .../>` from test XML: stub call result and web stub response counters are
now reset automatically at the start of every `Case`.
Inside one `Case`, all `Part` elements continue the shared sequence. If several sibling `Case`
elements intentionally consumed one result sequence, combine them into one `Case` with `Part`
elements.

### Replacing `BeanInit` with `<before>`/`<after>`

`<init type="BeanInit"><bean name="..." method="..."/></init>` (the intermediate form was
`<call .../>`) is no longer supported. Replace it with hooks:

* on a container — `<before applyTo="TestCase" bean="..." method="..."/>` (the old `BeanInit`
  without `applyTo` on a container ran before every `TestCase`);
* on a `Case` or `Part` — `<before bean="..." method="..."/>` (without `applyTo` the hook runs once
  for the declaring element);
* every call (`<bean>` or `<call>`) becomes a separate `<before>` in the same order; `<arg>`
  children are preserved;
* use `<after .../>` for cleanup; hooks without `applyTo` run once for the declaring element, while
  `applyTo="TestCase"`/`"TestPart"`/`"TestLeaf"` apply to every node of that scope.

`V0_4Migration` performs this conversion (it also converts `<bean>`/`<call>` to `<before>`).
`BeforeTest` and `AfterTest` remain programmatic hooks for logic depending on `Test` metadata.

## Where Containers May Be Declared

The probe reads only the local part of the configuration:

* `application*.yml`, `application*.properties` and profile-specific files;
* local `spring.config.import` (`classpath:`, `file:`, `configtree:`);
* `@SpringBootTest(properties)`, `@TestPropertySource`, `@ActiveProfiles`;
* system properties and environment variables.

Remote sources (Vault, Config Server, Consul) are not read by the probe: their locations are
treated as empty and no network call is made. Container declarations must therefore be available
locally. If the fully resolved configuration changes the container specification, the application
fails with a clear error instead of using the wrong container.

The following are not supported as container declaration sources:

* `@PropertySource` and `@DynamicPropertySource` on application configuration classes;
* `PropertySourceLocator` and property sources added by code;
* environment post-processors that need a context bean;
* the application under test bringing its own Spring Cloud bootstrap.

## Lifecycle

A container is started once per specification and reused by contexts. It is stopped when the last
context using it closes. If a test never creates a context, the container is stopped after the test
class. When the JUnit session ends, containers not held by any application context are stopped;
containers held by cached contexts are stopped when those contexts close.

## Parallel Startup

Independent containers of one test class start in parallel on the shared test execution pool. The
probe first binds the connections, then starts every container whose declaration is already
resolved. A connection that references an endpoint of another container starts after that endpoint
is published. The pool lives until the JUnit session ends and is reused by the following test
classes.

## Troubleshooting

* `connection '...' is not visible in the local configuration used by the probe` — the container
  declaration came from a remote source or from a source the probe does not read. Move it to
  `application*.yml`.
* `container specification changed after the probe` — the full configuration changed container
  settings. Keep container settings in the local configuration.
* The container does not start — check that the test is annotated with the module annotation and
  that the required profile is active through `@ActiveProfiles`.
