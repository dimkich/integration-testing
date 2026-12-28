Подготовка данных и Снимки базы
================================

[English version](../../en/redis/Data-Types.md)

Тестирование логики с Redis всегда состоит из двух шагов:

1. **Запись начального состояния (Seed):** С помощью блока `<init>` вы наполняете Redis тестовыми ключами.
2. **Проверка изменений (Assert):** С помощью блока `<diff>` вы описываете, какие ключи должны
   были добавиться, измениться или удалиться в базе после выполнения кода вашего приложения.

Решение проблемы двоеточий в ключах Redis
-----------------------------------------

В Redis принято разделять логические части ключа двоеточием, например: `user:profile:100`.
Однако в формате XML символ двоеточия зарезервирован для пространств имён (`namespace:tag`). Если вы
попытаетесь написать тег `<user:profile:100>`, XML-парсер выдаст ошибку синтаксиса.

Поэтому для ключей используйте тип `LinkedHashMapStringObject`: имя техническое, но оно даёт главное —
ключ передаётся обычной строкой в атрибуте `key="..."` внутри тега `<entry>`, где допустимы любые
символы, включая двоеточия:

```xml
<!-- Пример правильной записи ключа с двоеточием -->
<map type="LinkedHashMapStringObject">
    <entry key="user:profile:100">ACTIVE</entry>
</map>
```

В примерах `<init>` ниже карта ключей записывается именно так — просто подставляйте свои ключи в
атрибут `key`.

Инициализация базы через `<init>`
---------------------------------

Секция инициализации описывается в начале контейнера или тест-кейса. Для Redis используется тип
инициализатора `KeyValueStorageInit`:

```xml

<init type="KeyValueStorageInit" name="имя_подключения">
    <map type="LinkedHashMapStringObject">
        <!-- Ваши данные -->
    </map>
</init>
```

Объявление описывает **полное содержимое** подключения: на границе контейнера или тест-кейса
из базы удаляются ключи, отсутствующие в объявлении, и загружается объявленный `map`; изменения,
сделанные системой под тестом, не переходят в следующий кейс. Полная очистка базы при этом не
выполняется --- удаляются только лишние ключи. Внутри `Part` в базу добавляются только новые или
изменённые записи этой части, поэтому изменения предыдущих частей сохраняются. Пустое объявление
`<init type="KeyValueStorageInit" name="имя_подключения"/>` объявляет базу пустой.

При повторном полном объявлении (например, для каждого кейса внутри контейнера) заново
записываются только новые или изменённые ключи объявления и ключи, которые приложение меняло с
прошлого полного применения. Остальные объявленные ключи не перезаписываются. Ключи с TTL
перезаписываются всегда, чтобы TTL сбрасывался на каждом полном применении.

* `name` — имя подключения из `integration.testing.redis.connections` (например,
  `redissonConnectionFactory`).

Ключ в ненулевой базе при `multipleDatabases` объявляется объектом `RedisKey` с полями `db` и
`key` внутри `LinkedHashMapObjectObject`:

```xml
<init type="KeyValueStorageInit" name="имя_подключения">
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

Ключи без `RedisKey` записываются в базу `database` подключения (по умолчанию `0`).

Инициализатор поддерживает два формата записи данных: **Сокращённый** и **Полный**.

### Сокращённый формат (Abbreviated Format)

Используется для быстрой записи простых строк, чисел или флагов, когда у ключей нет времени жизни (TTL).

В этом формате значение ключа записывается текстом прямо внутри тега `<entry>`:

```xml

<init type="KeyValueStorageInit" name="redissonConnectionFactory">
    <map type="LinkedHashMapStringObject">
        <!-- Будет сохранено как строка (String) -->
        <entry key="global:app:status">ACTIVE</entry>

        <!-- Будет сохранено как строка "5000" (тип Integer в тесте подскажет парсеру тип значения) -->
        <entry key="config:timeout" type="Integer">5000</entry>

        <!-- Будет сохранено как строка "true" -->
        <entry key="feature:flag" type="Boolean">true</entry>

        <!-- Бинарные данные в кодировке Base64 -->
        <entry key="security:salt" type="byte[]">gQ==</entry>
    </map>
</init>
```

Атрибут `type` задаёт тип значения при чтении из XML; способ записи в Redis определяет схема
ключа — по умолчанию значение пишется строкой.

### Полный формат (Full Format)

Используется, когда вам необходимо задать время жизни ключа (`ttl`) или записать сложные структуры
данных (хэши, списки, множества, упорядоченные множества, стримы).

При полной записи значение ключа помечается `type="RedisEntry"`, а внутри располагаются теги
`<data>` (само значение) и `<ttl>` (длительность жизни):

```xml

<init type="KeyValueStorageInit" name="redissonConnectionFactory">
    <map type="LinkedHashMapStringObject">

        <!-- Пример строки с временем жизни 5 минут -->
        <entry key="temp:otp:code" type="RedisEntry">
            <data>9941</data>
            <ttl>PT5M</ttl> <!-- Формат ISO-8601: PT5M = 5 минут, PT30S = 30 секунд -->
        </entry>

    </map>
</init>
```

> **Совет:** Если TTL не требуется, используйте сокращённую запись без `RedisEntry` — примеры для
> каждого типа данных приведены ниже в соответствующих разделах.

Проверка изменений через `<diff>`
--------------------------------------------

Блок `<diff>` описывает, какие изменения произошли в Redis после работы вашего приложения.
Он строится на основе сравнения состояния «до» и «после» выполнения теста.

Запись хранилища — это ключ Redis (`key`), а при `multipleDatabases` — `db/key`. Операция задаётся
тегом элемента (`insert`, `update` или `delete`). Тело — значение ключа: строка пишется текстом, структура —
полями или элементами, TTL — атрибутом `ttl`. Значение, которого не было в базе, пишется как
`insert`, изменившееся — `update`, исчезнувшее — `delete`.

Пример: ключ удалён:

```xml
<diff storage="redissonConnectionFactory">
    <delete key="user:session:100"/>
</diff>
```

Пример: строка с TTL:

```xml
<diff storage="redissonConnectionFactory">
    <insert key="user:session:100" ttl="PT30M">ACTIVE_SESSION</insert>
</diff>
```

Пример: у хэша добавилось поле со своим TTL:

```xml
<diff storage="redissonConnectionFactory">
    <update key="user:profile:100" type="RedisHash">
        <insert key="temp_token" ttl="PT30S">token_abc_123</insert>
    </update>
</diff>
```

TTL пишется атрибутом у записи. Как и остальные атрибуты, он описывает состояние после теста:
`update` повторяет `ttl`, даже если TTL не изменился, а отсутствие атрибута значит, что TTL нет.
Уменьшение TTL от сдвига времени само по себе изменением не считается: оба снимка относятся к
одному виртуальному времени.

Поле хэша тоже может быть объектом: если тип field-ключа структурный, имя поля пишется
структурой `<key>` — так же, как ключ любой другой мапы; чтобы свернуть его в строку, верните
скаляр из `addDiffKeyPresenter` (см.
[Расширение diff](../Storage-Diff-Extensibility.md#ключ-записи--adddiffkeypresenter)).

XML-представление структур данных Redis
---------------------------------------

Ниже — готовые шаблоны записи значений для `<init>`: полный формат (с `RedisEntry`) и сокращённый
(без TTL). Для ZSET и STREAM показано, как тот же тип выглядит в `<diff>`; общий контракт собран в
разделе [Изменения хранилищ](../Storage-Diff.md).

### HASH (Хэши / Таблицы)

В Redis хэш хранит набор полей и значений. Фреймворк представляет его типом `RedisHash`.
Каждое поле хэша является самостоятельным элементом `RedisEntry`, поэтому каждому полю хэша можно
задать свой собственный TTL (команда `HPEXPIREAT`, Redis 7.4+).

```xml
<entry key="user:profile:100" type="RedisEntry">
    <data type="RedisHash">
        <!-- Обычное поле без TTL -->
        <entry>
            <key>username</key>
            <value>
                <data>Ivan</data>
            </value>
        </entry>
        <!-- Поле с индивидуальным временем жизни в 30 секунд -->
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

**Сокращённый формат (без TTL):**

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

### LIST (Списки)

Списки сохраняют строгий порядок добавления элементов. Представляются типом `RedisList`.

```xml
<entry key="notifications:queue" type="RedisEntry">
    <data type="RedisList">
        <value>первое_сообщение</value>
        <value>второе_сообщение</value>
    </data>
</entry>
```

**Сокращённый формат (без TTL):**

```xml
<entry key="notifications:queue" type="RedisList">
    <value>первое_сообщение</value>
    <value>второе_сообщение</value>
</entry>
```

### SET (Множества)

Множества содержат только уникальные элементы. Элементы пишутся в стабильном порядке: строки —
лексикографически, числа — численно. Представляются типом `RedisSet`.

```xml
<entry key="user:roles:1" type="RedisEntry">
    <data type="RedisSet">
        <value>ROLE_ADMIN</value>
        <value>ROLE_USER</value>
    </data>
</entry>
```

**Сокращённый формат (без TTL):**

```xml
<entry key="user:roles:1" type="RedisSet">
    <value>ROLE_ADMIN</value>
    <value>ROLE_USER</value>
</entry>
```

### ZSET (Sorted Set / Упорядоченные множества)

Каждая запись состоит из члена множества (`member`) и его числового балла (`score`), по которому
элементы сортируются. Тип — `RedisZSet`: мапа `member → score`; member — ключ записи, score —
значение.

**Полный формат:**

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

**Сокращённый формат (без TTL):**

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

**В diff** упорядоченное множество пишется той же мапой: member — ключ, score — значение (с
`type="BigDecimal"`, в отличие от `<init>`). Появившийся член — это `insert` поля, изменившийся
балл — `update` поля, исчезнувший член — `delete` поля:

```xml
<insert key="leaderboard" type="RedisZSet">
    <player_A type="BigDecimal">1500</player_A>
    <player_C type="BigDecimal">1200</player_C>
</insert>
```

Изменение балла не создаёт новый элемент, поэтому обновление множества — одна строка:

```xml
<update key="leaderboard" type="RedisZSet">
    <player_A type="BigDecimal">1700</player_A>
</update>
```

Если member — сложный объект, он пишется ключом map по общим правилам (сложный ключ — элементом
`<key>`); для компактного строкового ключа можно зарегистрировать
[`addDiffKeyPresenter`](../Storage-Diff-Extensibility.md#ключ-записи--adddiffkeypresenter):

```xml
<entry>
    <key type="CompositeKey">
        <namespace>crm</namespace>
        <id>42</id>
    </key>
    <value type="BigDecimal">1500</value>
</entry>
```

### STREAM (Стримы)

Стрим хранит записи с уникальным ID (например, `1716530000000-0`) и набором полей. Тип —
`RedisStream`: мапа `id → fields`; ID — ключ записи, поля — значение.

**Полный формат:**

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

**Сокращённый формат (без TTL):**

```xml
<entry key="orders:stream" type="RedisStream">
    <entry key="1716530000000-0">
        <order_id>ORD-99</order_id>
        <amount>450.00</amount>
    </entry>
</entry>
```

**В diff** стрим пишется той же мапой: ID записи — ключ, поля — тело. Появившаяся запись — это
`insert`, изменившееся поле — `update` поля, исчезнувшая запись — `delete`:

```xml
<insert key="orders:stream" type="RedisStream">
    <insert key="1716530000000-0">
        <order_id>ORD-99</order_id>
        <amount>450.00</amount>
    </insert>
</insert>
```

### HyperLogLog (HLL)

Поскольку HyperLogLog используется для вероятностного подсчёта уникальных элементов, фреймворк для
удобства тестирования сохраняет его как обычное уникальное множество элементов. Представляется типом
`RedisHyperLogLog`.

```xml
<entry key="unique:visitors" type="RedisEntry">
    <data type="RedisHyperLogLog">
        <value>user_ip_1</value>
        <value>user_ip_2</value>
    </data>
</entry>
```

**Сокращённый формат (без TTL):**

```xml
<entry key="unique:visitors" type="RedisHyperLogLog">
    <value>user_ip_1</value>
    <value>user_ip_2</value>
</entry>
```

---
[← На главную](../README.md)
