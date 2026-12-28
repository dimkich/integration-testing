Redis Integration Testing
=========================

[Russian version](../../ru/redis/README.md)

This module allows you to test your application's interaction with a Redis database. You can describe
test scenarios in XML files: write initial data to Redis before a test, invoke application
methods, and verify how the data in the database changed afterward.

The framework opens its own Redis connection (RESP2, Redis 5+) and does not use the application's
`RedisConnectionFactory`, so the driver used by the system under test — Jedis, Lettuce, Redisson
or a custom one — does not matter. Spring Data Redis is not required on the classpath.

How It Works
------------

You don't need to write manual assertions in Java. The framework does everything automatically:

1. **Data Preparation:** Before a test starts, the framework brings Redis to the state declared in
   `<init>`: it writes the declared keys and removes the keys outside the declaration.
2. **Test Execution:** Your test runs (e.g., a service method is called or a message is sent to
   a queue).
3. **Database Monitoring:** A special background mechanism captures any changes your
   application makes in Redis (creating, modifying, or deleting keys, or changing their TTL).
4. **Result Verification:** At the end of each case or part, the framework compares the Redis state
   it tracks through the replication stream with what you described in the `<diff>` block and
   displays the difference as a convenient visual diff if something went wrong.

Project Setup
-------------

To enable Redis tests, add the annotation to your test class in Java and declare a connection in
the configuration (see "Test Container" below):

```java
package com.example.redis;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.redis.EnableTestRedis;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.stream.Stream;

@EnableTestRedis // <-- This annotation enables Redis test support
@SpringBootTest
public class UserRedisIntegrationTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> redisTests() throws Exception {
        // Point to your XML test file
        return dynamicTestBuilder.build("tests/redis-user.xml");
    }
}
```

Test Container
--------------

`@EnableTestRedis` also activates the Redis container declared in `application.yml` (or
`application-<profile>.yml`):

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
```

The container is started only for tests with `@EnableTestRedis` — the configuration alone is not
enough. Docker is required for the container; an external Redis does not need it.

The default image is `redis:8.0.2-alpine` and the default port is `6379` inside the container (a
mapped port is published outside); container settings are described in
[Configuration](Configuration.md). When the application uses the same Redis, point it to the
published properties:

```yaml
spring:
  data:
    redis:
      host: ${integration.testing.redis.connections.redissonConnectionFactory.host}
      port: ${integration.testing.redis.connections.redissonConnectionFactory.port}
      password: ${integration.testing.redis.connections.redissonConnectionFactory.password}
```

For an external Redis, set `host` and `port` in the connection without a `container` block, or
disable the container with `container.enabled: false`.

Quick Start: Writing Your First Test
-------------------------------------

Create the file `src/test/resources/tests/redis-user.xml`. In this example we will:

* Clear the database before the test.
* Write a user session with the value `ACTIVE`.
* Verify that the key appeared in the database.
* Call the delete method and confirm the key is gone from Redis.

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- @formatter:off -->
<test type="Container">
    <!-- Declare the database empty: extra keys are removed before the test -->
    <init type="KeyValueStorageInit" name="redissonConnectionFactory" />

    <test type="Case" name="Testing sessions in Redis">
        
        <test type="Part" name="Step 1: Creating a session">
            <!-- Call the set method on the redisStringFacade bean -->
            <bean>redisStringFacade</bean>
            <method>set</method>
            <arg>user:session:100</arg>
            <arg>ACTIVE</arg>
            
            <!-- Verify that the key was added to Redis -->
            <diff storage="redissonConnectionFactory">
                <insert key="user:session:100">ACTIVE</insert>
            </diff>
        </test>

        <test type="Part" name="Step 2: Verifying session read">
            <bean>redisStringFacade</bean>
            <method>get</method>
            <arg>user:session:100</arg>
            <!-- The method should return ACTIVE -->
            <result>ACTIVE</result>
        </test>

        <test type="Part" name="Step 3: Deleting the session">
            <bean>redisStringFacade</bean>
            <method>delete</method>
            <arg>user:session:100</arg>
            <!-- The delete method returned true (success) -->
            <result type="Boolean">true</result>
            
            <!-- Verify that the key was actually removed from Redis -->
            <diff storage="redissonConnectionFactory">
                <delete key="user:session:100"/>
            </diff>
        </test>
        
    </test>
</test>
```

Pub/Sub Push Messages
----------------------

The module also captures Redis Pub/Sub pushes (`PUBLISH`/`SPUBLISH`) as messages: they can be
asserted in `<outboundMessage>` and sent from a test with `<inboundMessage>`. Channels are
matched by the same `schemas` as keys; see [Push Messages](Push-Messages.md) for details.

Supported Redis Data Types
--------------------------

You can work with all major Redis data types:

| Redis Type            | Description                                                                                        |
|-----------------------|----------------------------------------------------------------------------------------------------|
| **String**            | Plain text                                                                                         |
| **Hash**              | A set of field-value pairs (like folders with files). Each field can have its own TTL (Redis 7.4+) |
| **List**              | An ordered list of elements where insertion order matters                                          |
| **Set**               | A collection of unique elements (no duplicates)                                                    |
| **Sorted Set** (ZSet) | Elements with a numeric score that determines sorting order                                        |
| **Stream**            | A message queue where each message has a unique ID (e.g., `1698400000000-0`) and a set of fields   |
| **HyperLogLog** (HLL) | A structure for estimating unique element count (displayed as a regular unique set in tests)       |

---
[← Back to Home](../README.md)
