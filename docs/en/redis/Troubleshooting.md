Troubleshooting Common Redis Test Issues
=========================================

[Russian version](../../ru/redis/Troubleshooting.md)

When writing integration tests with Redis, you may encounter typical configuration errors,
data type mismatches, or test hangs. This guide covers the most common problems and their
solutions.

Error: Method not found in bean `<bean_name>`
---------------------------------------------

### Symptoms

Your test fails when calling a Spring bean method with the following log message:

```
java.lang.RuntimeException: Method rPush not found in bean redisStringFacade
```

### Cause 1: Missing type for non-string arguments in XML

By default, all `<arg>` tags in XML without an explicit `type` attribute
are treated by the framework as strings (`String`). If your Java method accepts `Integer`,
`Long`, or `Boolean`, Java reflection cannot match the types.

**How to fix:** Always explicitly specify types for numbers and booleans:

```xml
<!-- ❌ Incorrect (looks for a method with a String parameter) -->
<arg>10</arg>

        <!-- ✅ Correct -->
<arg type="Integer">10</arg>
```

### Cause 2: Wrong type for variable-length arguments (Varargs)

If you are calling a method with varargs (e.g., `String... values`), passing a list of
elements as a regular `ArrayList` will cause an error because Java reflection expects
a strict `Object[]` array.

**How to fix:** Wrap the list of arguments in the `Object[]` type:

```xml
<!-- Method: public Long rPush(String key, String... values) -->
<arg>my:list:key</arg>
        <!-- ✅ Explicitly wrap varargs in an array -->
<arg type="Object[]">
<item>value_1</item>
<item>value_2</item>
</arg>
```

Error: No handler for `<Event_Class>`
--------------------------------------

### Symptoms

When executing an operation in Redis, the background replicator fails with a critical error
that is then propagated to your test:

```
java.lang.UnsupportedOperationException: No handler for com.moilioncircle.redis.replicator.rdb.datatype.KeyStringValueModule
```

### Cause and Solution

The background network replicator encountered an event in the incoming data stream for which
no handler is registered in the test environment. This most often occurs when using third-party
Redis modules (e.g., writing JSON documents via RedisJSON, which generates
`KeyStringValueModule` events) or when writing complex system objects.

Since the replicator does not know how to parse the structure of this event, it cannot
continue and terminates the replication stream with an error.

**How to fix:** To support a new event type, implement a corresponding handler in your test
Java code — `RedisSnapshotHandler` (if the event occurs during RDB snapshot reading) or
`RedisStreamHandler` (if the event occurs during live command stream reading). A detailed
example of writing such a handler is provided in the `Extensibility.md` guide.

Error: Test hangs or Redis Sync Timeout
----------------------------------------

### Symptoms

The test starts but "hangs" for several seconds, then fails with the following error:

```
java.lang.RuntimeException: Redis Sync Timeout/Error for [redissonConnectionFactory] using PUBLISH
```

### Cause and Solution

The blocking sync barrier (`RedisSyncBarrier`) sent a marker Pub/Sub `PUBLISH` command to
Redis, but the background replication thread could not read it from the network within the
allotted time (default 5 seconds).

**How to fix:**

1. **Check the console logs above the error:** If the background replication thread failed
   (e.g., due to an incorrect password or authentication error), the error is recorded in the
   sync state and rethrown with its real stack trace. Fix the root cause (e.g., provide the
   correct password in `application-test.yml`).
2. **Check that the database is running:** Ensure the Docker Redis container started
   successfully and is responding to requests.
3. **Increase the timeout:** If the database is overloaded, or you are running tests on a
   slow machine (e.g., in CI/CD), increase the barrier timeout in `application-test.yml`:

```yaml
integration:
  testing:
    redis:
      # Increase sync timeout to 15 seconds
      syncBarrierTimeoutMs: 15000
```

Pub/Sub Channel Conflict
------------------------

### Symptoms

Redis tests pass in isolation but start failing with `Redis Sync Timeout` when new Pub/Sub
subscriptions are added to the project.

### Cause

The framework uses the reserved Pub/Sub channel `__integration_testing_sync__` for the
sync barrier handshake. If your application (or a third-party library) subscribes to the
same channel, the barrier messages may be intercepted and never reach the replicator.

### Solution

Ensure that neither your application code nor your test scenarios subscribe to the
`__integration_testing_sync__` channel. If necessary, rename the channel in your code,
avoiding the `__integration_testing_` prefix.

Problem: Database changes not showing in `<diff>` (empty diff)
----------------------------------------------------------------------

### Symptoms

The application ran successfully and wrote data to Redis, but the `<diff>` block
shows no database changes (or shows an empty block).

### Cause 1: Connection name mismatch in YAML

You configured serialization schemas for one connection name, but your application uses
a different one.

**How to fix:** Ensure that the `connections` block of your YAML configuration declares a
connection with the same name used in `<init name="...">` and in the `storage` attribute of
`<diff>` (see `Configuration.md` for details). This is a logical name; it does not have to match
the application's `RedisConnectionFactory` bean name.

### Cause 2: Key matched an ignore filter (`ignore: true`)

Your key's prefix may have matched one of the masks for which ignoring is configured
in YAML.

**How to fix:** Check the `schemas` section in `application-test.yml`. Make sure your
business keys do not fall under the technical key masks you decided to hide.

### Cause 3: Multiple database mode is not enabled

Your application executes `SELECT 1` (writes to database index 1), but the `multipleDatabases`
parameter is not enabled in the connection settings. In this case, the replicator does not add the
`db/` prefix to keys: same-named keys from different databases collapse into one snapshot, and an
expected `1/...` key does not match the actual one.

**How to fix:** Enable multiple database support in the connection properties:

```yaml
connections:
  redisConnectionFactory:
    multipleDatabases: true   # <-- Enables correct key separation by database
```

Problem: Push messages missing from `outboundMessage`
------------------------------------------------------

### Symptoms

The application published a Pub/Sub message (or the test sent an `<inboundMessage>`), but the
push does not appear in `<outboundMessage>` — or, conversely, an unexpected push appears.

### Cause 1: The channel is ignored (`ignore: true`)

A schema prefix matching the channel has `ignore: true`, so capture is skipped. This is the
intended way to hide technical channels.

**How to fix:** Check the `schemas` section in `application-test.yml` and remove or narrow the
ignore prefix for the channel under test.

### Cause 2: The push belongs to another connection

`connection` in the assertion is the connection name from
`integration.testing.redis.connections` on which the push was observed. When several connections
share one Redis, each captures the same push; ignored prefixes hide the copies you do not assert.

**How to fix:** Specify `connection` explicitly in `<inboundMessage>`/`<outboundMessage>` and
mark duplicate captures with `ignore: true`.

### Cause 3: The SUT has not processed the inbound push yet

The application handles a push asynchronously. The framework waits for the replication stream
to catch up, but not for the SUT side.

**How to fix:** Await the SUT reaction explicitly in the test (for example, with a facade
method) before asserting.

### Cause 4: The push was sent by the test itself

A push sent from a test is filtered out by its transport identity and does not appear in
`<outboundMessage>`. Pushes published during application startup are not filtered: hide
technical channels with `ignore: true` if they should not be asserted.

**How to fix:** Publish pushes inside the test and assert only SUT-produced messages. See
[Push-Messages.md](Push-Messages.md).

Framework Redis Connection Errors
---------------------------------

### Symptoms

`RedisClientException` in the logs: `Cannot connect to Redis [...]`, `Redis authentication
failed`, `Redis command [...] failed`. A `Redis Sync Timeout` is separate: it is a plain
`RuntimeException` from the replication barrier, not a `RedisClientException`.

### What to check

1. For an external Redis, `host`/`port` are set explicitly — in
   `integration.testing.redis.connections.<name>` or at the global `integration.testing.redis.*`
   level. Without `host`, the connection is containerized: declare it in `application.yml` and check
   that the test is annotated with `@EnableTestRedis`. The module does not read
   `embedded.redis.*`/`spring.data.redis.*`.
2. `user`/`password` are set for a protected Redis.
3. `timeoutMs` is sufficient for your environment (default `5000` ms).
4. For TLS, `ssl: true` is enabled and the server certificate is trusted by the JVM.

The framework does not use the application's `RedisConnectionFactory`, so SUT driver settings
(for example, Redisson `Config`) do not affect it; configure the `connections` block instead.

### Redis 5 and hash field TTL

The connection and all service commands work with Redis 5+. However, per-field hash TTL
(`HPEXPIREAT`) was introduced only in Redis 7.4. If `ttl`/`expireAt` is set on `RedisHash`
fields in test data, writing such a value fails with `unknown command` on Redis 5–7.2. Key-level
TTL (`PEXPIREAT`) works on all supported versions.

---
[← Back to Home](../README.md)
