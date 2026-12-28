Data Preparation and Database Snapshots
========================================

[Russian version](../../ru/redis/Data-Types.md)

Testing logic with Redis always consists of two steps:

1. **Writing the Initial State (Seed):** Using the `<init>` block you populate Redis with test keys.
2. **Verifying Changes (Assert):** Using the `<diff>` block you describe which keys should
   have been added, changed, or deleted in the database after your application code ran.

Solving the Colon Problem in Redis Keys
----------------------------------------

Redis conventionally separates logical parts of a key with a colon, e.g.: `user:profile:100`.
However, in XML the colon character is reserved for namespaces (`namespace:tag`). If you try to
write a tag like `<user:profile:100>`, the XML parser will throw a syntax error.

That is why you should use the `LinkedHashMapStringObject` type for keys: the name is technical, but
what matters is that the key is passed as a plain string in the `key="..."` attribute inside the
`<entry>` tag, where any characters are allowed, including colons:

```xml
<!-- Example of correctly writing a key with a colon -->
<map type="LinkedHashMapStringObject">
    <entry key="user:profile:100">ACTIVE</entry>
</map>
```

In the `<init>` examples below the key map is written exactly like this — just put your own keys
into the `key` attribute.

Initializing the Database via `<init>`
--------------------------------------

The initialization section is described at the beginning of a container or test case. For Redis,
the `KeyValueStorageInit` initializer type is used:

```xml

<init type="KeyValueStorageInit" name="connection_name">
    <map type="LinkedHashMapStringObject">
        <!-- Your data -->
    </map>
</init>
```

The declaration describes the **complete content** of the connection: at a container or test case
boundary the framework removes keys absent from the declaration and loads the declared `map`, so
changes made by the system under test do not leak into the next case. The database is not fully
cleared: only the extra keys are deleted. Inside a `Part` only new or changed entries of that part
are added, so changes made by earlier parts survive. An empty declaration
`<init type="KeyValueStorageInit" name="connection_name"/>` declares the database empty.

On a repeated full declaration (for example, for every case inside a container), only new or changed
keys of the declaration and keys changed by the application since the previous full apply are
written again. Other declared keys are not rewritten. Keys with a TTL are always rewritten so the TTL
is reset on every full apply.

* `name` — the connection name from `integration.testing.redis.connections` (for example,
  `redissonConnectionFactory`).

A key in a non-zero database with `multipleDatabases` is declared as a `RedisKey` object with `db`
and `key` fields inside `LinkedHashMapObjectObject`:

```xml
<init type="KeyValueStorageInit" name="connection_name">
    <map type="LinkedHashMapObjectObject">
        <entry>
            <key type="RedisKey">
                <db>1</db>
                <key>user:profile:100</key>
            </key>
            <value>ACTIVE</value>
        </entry>
    </map>
</init>
```

Keys without `RedisKey` are written to the connection's `database` (0 by default).

The initializer supports two data formats: **Abbreviated** and **Full**.

### Abbreviated Format

Used for quickly writing simple strings, numbers, or flags when keys have no TTL.

In this format, the key value is written as text directly inside the `<entry>` tag:

```xml

<init type="KeyValueStorageInit" name="redissonConnectionFactory">
    <map type="LinkedHashMapStringObject">
        <!-- Will be saved as a String -->
        <entry key="global:app:status">ACTIVE</entry>

        <!-- Will be saved as the string "5000" (the Integer type hints the parser) -->
        <entry key="config:timeout" type="Integer">5000</entry>

        <!-- Will be saved as the string "true" -->
        <entry key="feature:flag" type="Boolean">true</entry>

        <!-- Binary data in Base64 encoding -->
        <entry key="security:salt" type="byte[]">gQ==</entry>
    </map>
</init>
```

The `type` attribute sets the value type when reading from XML; how the value is written to Redis
is determined by the key schema — by default the value is written as a string.

### Full Format

Used when you need to set a key's time-to-live (`ttl`) or write complex data structures (hashes,
lists, sets, sorted sets, streams).

In full mode, the key value is marked with `type="RedisEntry"`, and the `<data>` (the value
itself) and `<ttl>` (the lifetime duration) tags are placed inside:

```xml

<init type="KeyValueStorageInit" name="redissonConnectionFactory">
    <map type="LinkedHashMapStringObject">

        <!-- Example string with a 5-minute TTL -->
        <entry key="temp:otp:code" type="RedisEntry">
            <data>9941</data>
            <ttl>PT5M</ttl> <!-- ISO-8601 format: PT5M = 5 minutes, PT30S = 30 seconds -->
        </entry>

    </map>
</init>
```

> **Tip:** If TTL is not needed, use the abbreviated format without `RedisEntry` — examples for each
> data type are shown in the sections below.

Verifying Changes via `<diff>`
------------------------------------------

The `<diff>` block describes what changes occurred in Redis after your application ran.
It is built by comparing the state "before" and "after" the test execution.

A storage record is a Redis key: the `key` attribute, or `db/key` when `multipleDatabases` is
enabled. The operation is the element tag (`insert`, `update` or `delete`). The body is the key
value: a string is written as text, a structure as fields or items, a TTL as the `ttl` attribute. A
value that did not exist is written as `insert`, a changed one as `update`, a removed one as
`delete`.

Example: the key was deleted:

```xml
<diff storage="redissonConnectionFactory">
    <delete key="user:session:100"/>
</diff>
```

Example: a string with a TTL:

```xml
<diff storage="redissonConnectionFactory">
    <insert key="user:session:100" ttl="PT30M">ACTIVE_SESSION</insert>
</diff>
```

Example: a field with its own TTL was added to a hash:

```xml
<diff storage="redissonConnectionFactory">
    <update key="user:profile:100" type="RedisHash">
        <insert key="temp_token" ttl="PT30S">token_abc_123</insert>
    </update>
</diff>
```

The TTL is an ordinary attribute of the record. Like every attribute, it describes the state after
the test: an `update` repeats the `ttl` even when the TTL did not change, and a record without the
attribute has no TTL. A TTL decrease caused by a time shift is not a change by itself: both snapshots
refer to the same virtual time.

A hash field key can be an object too: when the field key type is structured, the field name is
written as a `<key>` structure, exactly like a key of any other map; return a scalar from
`addDiffKeyPresenter` to shorten it to a line (see
[Diff Extensibility](../Storage-Diff-Extensibility.md#record-key--adddiffkeypresenter)).

XML Representation of Redis Data Structures
-------------------------------------------

Below are ready-to-use value templates for `<init>`: the full format (with `RedisEntry`) and the
abbreviated one (no TTL). For ZSET and STREAM it is also shown how the same type looks in `<diff>`;
the shared contract is collected in [Storage Changes](../Storage-Diff.md).

### HASH

In Redis, a hash stores a set of fields and values. The framework represents it with the `RedisHash`
type. Each hash field is an independent `RedisEntry`, so each field can have its own TTL (via the
`HPEXPIREAT` command, Redis 7.4+).

```xml
<entry key="user:profile:100" type="RedisEntry">
    <data type="RedisHash">
        <!-- Field without TTL (permanent) -->
        <entry>
            <key>username</key>
            <value>
                <data>Ivan</data>
            </value>
        </entry>
        <!-- Field with an individual TTL of 30 seconds -->
        <entry>
            <key>temp_token</key>
            <value>
                <data>token_abc_123</data>
                <ttl>PT30S</ttl>
            </value>
        </entry>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml
<entry key="user:profile:100" type="RedisHash">
    <entry>
        <key>username</key>
        <value>
            <data>Ivan</data>
        </value>
    </entry>
    <entry>
        <key>role</key>
        <value>
            <data>admin</data>
        </value>
    </entry>
</entry>
```

### LIST

Lists preserve strict insertion order. They are represented by the `RedisList` type.

```xml
<entry key="notifications:queue" type="RedisEntry">
    <data type="RedisList">
        <value>first_message</value>
        <value>second_message</value>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml
<entry key="notifications:queue" type="RedisList">
    <value>first_message</value>
    <value>second_message</value>
</entry>
```

### SET

Sets contain only unique elements. Elements are written in a stable order: strings
lexicographically, numbers numerically. Represented by the `RedisSet` type.

```xml
<entry key="user:roles:1" type="RedisEntry">
    <data type="RedisSet">
        <value>ROLE_ADMIN</value>
        <value>ROLE_USER</value>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml
<entry key="user:roles:1" type="RedisSet">
    <value>ROLE_ADMIN</value>
    <value>ROLE_USER</value>
</entry>
```

### ZSET (Sorted Set)

Each record consists of a member and its numeric score, which determines sort order. The type is
`RedisZSet`: a `member → score` map; the member is the record key and the score is its value.

**Full format:**

```xml
<entry key="leaderboard" type="RedisEntry">
    <data type="RedisZSet">
        <entry>
            <key>player_A</key>
            <value>1500</value>
        </entry>
        <entry>
            <key>player_B</key>
            <value>2100.5</value>
        </entry>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml
<entry key="leaderboard" type="RedisZSet">
    <entry>
        <key>player_A</key>
        <value>1500</value>
    </entry>
    <entry>
        <key>player_B</key>
        <value>2100.5</value>
    </entry>
</entry>
```

**In a diff** the sorted set is written by the same map: a member is the key and its score is the
value (with `type="BigDecimal"`, unlike `<init>`). A member that appears is a field `insert`, a
changed score is a field `update`, and a removed member is a field `delete`:

```xml
<insert key="leaderboard" type="RedisZSet">
    <player_A type="BigDecimal">1500</player_A>
    <player_C type="BigDecimal">1200</player_C>
</insert>
```

A score change keeps the member in place, so an update is one line:

```xml
<update key="leaderboard" type="RedisZSet">
    <player_A type="BigDecimal">1700</player_A>
</update>
```

If a member is a complex object, it is written as a map key by the general rules (a complex key is a
`<key>` element); to shorten a key to a string, register
[`addDiffKeyPresenter`](../Storage-Diff-Extensibility.md#record-key--adddiffkeypresenter):

```xml
<entry>
    <key type="CompositeKey">
        <namespace>crm</namespace>
        <id>42</id>
    </key>
    <value type="BigDecimal">1500</value>
</entry>
```

### STREAM

A stream stores records with a unique ID (for example, `1716530000000-0`) and a set of fields.
The type is `RedisStream`: an `id → fields` map; the ID is the record key and fields are its value.

**Full format:**

```xml
<entry key="orders:stream" type="RedisEntry">
    <data type="RedisStream">
        <entry key="1716530000000-0">
            <order_id>ORD-99</order_id>
            <amount>450.00</amount>
        </entry>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml
<entry key="orders:stream" type="RedisStream">
    <entry key="1716530000000-0">
        <order_id>ORD-99</order_id>
        <amount>450.00</amount>
    </entry>
</entry>
```

**In a diff** a stream is written by the same map: the record ID is the key and fields are the
body. A new record is an `insert`, a changed field is a field `update`, and a removed record is a
`delete`:

```xml
<insert key="orders:stream" type="RedisStream">
    <insert key="1716530000000-0">
        <order_id>ORD-99</order_id>
        <amount>450.00</amount>
    </insert>
</insert>
```

### HyperLogLog (HLL)

Since HyperLogLog is used for probabilistic unique element counting, the framework stores it
as a regular unique set for testing convenience. Represented by the `RedisHyperLogLog` type.

```xml
<entry key="unique:visitors" type="RedisEntry">
    <data type="RedisHyperLogLog">
        <value>user_ip_1</value>
        <value>user_ip_2</value>
    </data>
</entry>
```

**Abbreviated format (no TTL):**

```xml

<entry key="unique:visitors" type="RedisHyperLogLog">
    <value>user_ip_1</value>
    <value>user_ip_2</value>
</entry>
```

---
[← Back to Home](../README.md)
