S3 Integration Testing
======================

[Russian version](../../ru/s3/README.md)

This module lets you test an application that works with S3-compatible object storage. Test
scenarios are declared in XML: before a test you declare buckets and objects, then call the
application code and verify which objects appeared, changed or disappeared.

The framework opens its own S3 connection and does not use the application's client (`S3Client`,
`MinioClient` or a custom wrapper), so the library used by the system under test does not matter.
An embedded MinIO is started with Testcontainers, but the module also works with an external
S3-compatible endpoint.

How It Works
------------

1. **Data Preparation.** Before a test, the `<init type="S3StorageInit">` declaration is applied:
   declared buckets are created, declared objects are uploaded, and undeclared objects and buckets
   of the managed set are deleted.
2. **Test Execution.** Your scenario runs: a service method is called, a request is sent, or a
   message is published.
3. **State Reading.** After the test, the framework recursively lists objects in the managed
   buckets. Size and ETag show which objects changed; bodies of unchanged objects are not
   downloaded again. For changed objects, the body and Content-Type are read.
4. **Result Verification.** The body is deserialized according to the module rules (JSON, XML,
   YAML, string or bytes) and compared with the `<diff>` block. Bucket existence is also checked.
5. **Moving to the Next Test.** The next `init` restores its declared state, so SUT changes do not
   leak into neighbouring cases.

S3 does not push change events to the framework: the state is read by listing. The background
prefetch for MinIO is only an optimization; the diff works the same without it.

Project Setup
-------------

Add the module dependency:

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing.s3</groupId>
    <artifactId>integration-testing-s3</artifactId>
</dependency>
```

Enable S3 support with one annotation on the test class:

```java
package com.example.s3;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.s3.EnableTestS3;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestS3
@SpringBootTest
@ActiveProfiles("test")
public class DocumentS3IntegrationTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> s3Tests() {
        return dynamicTestBuilder.build("tests/s3-documents.xml");
    }
}
```

S3 settings are read during the Spring Cloud bootstrap phase and belong in `bootstrap-test.yml`
(or `bootstrap.yml`), not only in `application-test.yml`. Containers are started only for tests
annotated with `@EnableTestS3`; the bootstrap configuration alone is not enough:

```yaml
integration:
  testing:
    s3:
      connections:
        s3:
          container:
            type: minio
          access-key: testAccessKey
          secret-key: testSecretKey
          buckets:
            - documents
          default-bucket: documents
```

An embedded container requires Docker. An external endpoint does not; configure it with `host` and
credentials — see [Configuration](Configuration.md).

Quick Start: Your First Test
----------------------------

Create `src/test/resources/tests/s3-documents.xml`. In this example we will:

* declare the `documents` bucket with one JSON object;
* call an application method that changes the order status;
* verify that only the status of the object changed in S3.

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- @formatter:off -->
<test type="Container" name="Documents">
    <init type="S3StorageInit" name="s3">
        <bucket name="documents">
            <object key="orders/order-1.json">
                <content contentType="application/json" type="LinkedHashMap">
                    <id>order-1</id>
                    <customer>Anton</customer>
                    <status>NEW</status>
                </content>
            </object>
        </bucket>
    </init>

    <test type="Case" name="Order is processed">
        <bean>orderService</bean>
        <method>process</method>
        <arg>order-1</arg>

        <diff storage="s3">
            <update key="documents/orders/order-1.json" type="LinkedHashMap"
                    contentType="application/json">
                <status>DONE</status>
            </update>
        </diff>
    </test>
</test>
```

`storage` in `<diff>` is the connection name from `integration.testing.s3.connections`, while
`name` in `<init>` is the storage name. In the simple case they are the same.

Supported Content Formats
-------------------------

| Format   | How it looks in a test                            |
|----------|---------------------------------------------------|
| `string` | Plain text; also used for `text/*`                |
| `json`   | JSON structure; `<diff>` compares fields          |
| `xml`    | XML structure; `<diff>` compares elements         |
| `yaml`   | YAML structure; `<diff>` compares fields          |
| `bytes`  | Raw bytes; written in Base64 with `type="byte[]"` |

If no explicit source is configured, the format is chosen by Content-Type and key extension. The
selection order and charset handling are described in
[Serde and Content Types](Serde-and-Content-Types.md).

Next Steps
----------

* **[Configuration](Configuration.md)** — connections, containers, buckets, key patterns and
  serde inheritance.
* **[Data and Diff](Data-and-Diff.md)** — `S3StorageInit`, objects, buckets, `<diff>` and the data
  lifecycle.
* **[Serde and Content Types](Serde-and-Content-Types.md)** — format selection, charset,
  `target-class`, `object-mapper-ref` and `binary-envelope`.
* **[Extensibility](Extensibility.md)** — custom `SerdeCodec`, providers and adapters.
* **[Troubleshooting](Troubleshooting.md)** — Docker, buckets, empty diff, charset and prefetch.

---
[← Back to Main](../README.md)
