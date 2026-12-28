Сериализация и десериализация (Serde)
=====================================

[English version](../../en/kafka/Serde.md)

Зачем это нужно
---------------

Фреймворк обменивается с брокером сырыми байтами: перед отправкой `<inboundMessage>` сообщение нужно
сериализовать, а пойманные сообщения приложения — десериализовать, чтобы показать их в Diff. Тем,
каким способом это делается, управляет настройка `serializer`/`deserializer` для топика. Клиенты
самого приложения при этом не подменяются — приложение продолжает работать со своим сериализатором.

Настройка по умолчанию
----------------------

Если для топика ничего не настроено, используются строки:

* `key` — строка (UTF-8);
* `value` — строка (UTF-8);
* `headers` — простые заголовки «как есть» (plain-формат).

Этого достаточно для быстрого старта и текстовых сообщений.

Две схемы настройки
-------------------

**База записи.** Поля `type`, `bean-ref`, `target-class`, `object-mapper-ref`, `properties` и настройки
`spring-json`/`spring-xml` на уровне записи — это база для всех частей: при загрузке
конфигурации они вливаются в компоненты `value`, `key` и `headers`, а заданное в компоненте
значение перекрывает базу. Если база не задаёт формат, части используют значения по умолчанию:
`key` и `value` — строки, `headers` — plain.

```yaml
"order-out":
  deserializer:
    type: json
    target-class: com.example.kafka.OrderEvent
    key:
      type: string
```

**По частям.** Ключ, значение и заголовки настраиваются отдельно; части перекрывают базу по полям:

```yaml
"order-out":
  deserializer:
    type: json
    key:
      type: string
    value:
      target-class: com.example.kafka.OrderEvent
    headers:
      type: org.springframework.kafka.support.DefaultKafkaHeaderMapper
```

Поля базы наследуются всеми частями; если у части источник FQCN или `bean-ref`, `target-class` и
`object-mapper-ref` в базе оставлять нельзя — задайте их в той части, которой они нужны.

Компоненты можно задавать и явно — база дополнит их незаданные поля: например,
`value: {binary-envelope: ...}` работает вместе с `type: json` на уровне записи.

Справочник провайдеров
----------------------

Общие для всех платформ провайдеры (`string`, `json`, `xml`, `yaml`, `bytes`), поля
`target-class`/`object-mapper-ref` и правила выбора источника описаны в
[обзоре Serde](../serde/README.md). В Kafka перечисленные ниже провайдеры доступны и целиком,
и в частях; таблица уточняет роли:

| `type`                                   | Где доступен   | Что делает                                                                                                                 |
|------------------------------------------|----------------|----------------------------------------------------------------------------------------------------------------------------|
| `string`, `json`, `xml`, `yaml`, `bytes` | запись и части | форматы ядра — см. [обзор Serde](../serde/README.md)                                                                       |
| `spring-json`                            | запись и части | `JsonSerializer`/`JsonDeserializer` Spring Kafka с информацией о типе в заголовках; в `headers` — Spring-маппер заголовков |
| `spring-xml`                             | запись и части | то же самое для XML                                                                                                        |
| полное имя класса                        | запись и части | указанный класс создаётся и используется как есть                                                                          |
| `bean-ref`                               | запись и части | готовый Spring-бин используется как есть                                                                                   |

На уровне записи в `type`/`bean-ref` можно указать и нативный Kafka `Serializer`/`Deserializer` или
`Serde` (для `Serde` используются его `serializer()` и `deserializer()`): после мержа он станет
serde всех частей, если часть не перекрыта своей конфигурацией.

`spring-json`/`spring-xml` можно применять и к отдельным частям: в `key`/`value` он работает как
`JsonSerializer`/`JsonDeserializer` (в `key` пишется `__Key_TypeId__`, в `value` — `__TypeId__`),
в `headers` — как Spring-маппер заголовков.

Если база не задана и настроен только `value`, то `key` остаётся строкой, а
`headers` — plain-заголовками.

`binary-envelope` — шаблон бинарного конверта (см. [Бинарные упаковки](../serde/Binary-Envelopes.md)) —
можно добавить только к частям `key`/`value`: подходит любой источник части — провайдер ядра
(`json`/`xml`/…), `spring-json`/`spring-xml` или нативный Kafka `Serializer`/`Deserializer`
(`type` с FQCN или `bean-ref`). На уровне записи целиком `binary-envelope`
не поддерживается: чтобы обернуть значение, задайте конверт в `value` (например,
`value: {binary-envelope: ...}` рядом с `type: json` на уровне записи). В `headers` конверт
не поддерживается: заголовки сериализуются по значению.

Передача параметров в нативный сериализатор (`properties`)
-----------------------------------------------------------

Для источника, заданного полным именем класса в `type`, можно передать параметры в `configure`:

```yaml
integration:
  testing:
    kafka:
      connections:
        platform:
          serializer:
            type: com.example.serde.CustomSerializer
            properties:
              custom.format: JSON
              custom.types: com.example.Letter
```

`properties` можно задавать в блоках `serializer`/`deserializer` на любом уровне — глобально, на
подключении, топике или в части (`key`/`value`/`headers`). Карты наследуются и мержатся по ключам,
значение дочернего уровня побеждает; `deserializer` настраивается отдельно. Ключи с точкой
передаются в `configure` как есть.

Параметры применяются только к FQCN-источнику (`type` с точкой): для `Serializer`/`Deserializer`
вызывается `configure(Map, boolean)`, для `Serde` — его `configure`, для `Configurable` или
источника с одноаргументным `configure(Map)` — соответствующий вызов. Флаг `isKey` равен `true`
для `key` и `false` для `value`/`headers`. Для `bean-ref` `configure` не вызывается — бин
принадлежит приложению и уже настроен им. Именованные провайдеры (`spring-json`/`spring-xml` и
т.п.) используют собственные поля настройки.

Настройки `spring-json` и `spring-xml`
--------------------------------------

Mapper для этих провайдеров выбирается так: `object-mapper-ref`, иначе — единственный бин
`ObjectMapper` (`spring-json`) или `XmlMapper` (`spring-xml`). Если бина нет, создаётся стандартный
mapper: для JSON — с настройками Spring Kafka, для XML — стандартный `XmlMapper`.

Эти провайдеры пишут имя класса в заголовки Kafka, что позволяет десериализовать полиморфные данные:

| Поле                    | Где применяется | Описание                                                                                                                       |
|-------------------------|-----------------|--------------------------------------------------------------------------------------------------------------------------------|
| `add-type-info-headers` | сериализация    | добавлять имя класса в заголовки (`true`/`false`); Spring по умолчанию добавляет                                               |
| `use-type-info-headers` | десериализация  | читать имя класса из заголовков                                                                                                |
| `trusted-packages`      | десериализация  | список доверенных пакетов для разбора типа; по умолчанию Spring доверяет только `java.util` и `java.lang`; `*` — разрешить все |
| `target-class`          | десериализация  | класс для разбора значения — см. пояснение ниже                                                                                |

`target-class` у `spring-json`/`spring-xml` задаёт класс для разбора значения. Если он задан для
`value`, заголовок типа не читается — значение всегда разбирается в этот класс. Чтобы заголовок типа
имел приоритет, а `target-class` был запасным вариантом, задайте ещё `use-type-info-headers: true`.

Пример полиморфной пары:

```yaml
"order-events":
  serializer:
    type: spring-json
    add-type-info-headers: true
  deserializer:
    type: spring-json
    use-type-info-headers: true
    trusted-packages: "*"
```

В `<inboundMessage>` тип значения можно указать прямо в XML, и тогда фреймворк сериализует его как
объект:

```xml

<inboundMessage type="KafkaRecord" connection="kafka1" topic="order-events">
    <key>order-1</key>
    <value type="OrderEventDto">
        <orderId>order-1</orderId>
        <status>PROCESSED</status>
    </value>
</inboundMessage>
```

Заголовок `__TypeId__` сериализатор `spring-json`/`spring-xml` добавляет сам, а при чтении удаляет
его из пойманной записи — в ожидании `<outboundMessage>` основного подключения его не будет (он
виден только на подключении-мониторе).

Сериализация заголовков
-----------------------

Заголовки можно описывать двумя способами:

* **plain-формат (по умолчанию, когда база не задаёт формат заголовков)** — каждое значение
  записывается как строка; повторяющиеся значения сохраняются в порядке появления. Подходит для
  простых текстовых заголовков.
* **`DefaultKafkaHeaderMapper`** — Spring-маппер: кодирует значения с типами и добавляет служебный
  заголовок `spring_json_header_types`, по которому при чтении восстанавливает их типы. Заголовок
  `__TypeId__` специально не обрабатывается и переносится как обычный (в XML — `type="byte[]"`).
  Указывается явно:

```yaml
headers:
  type: org.springframework.kafka.support.DefaultKafkaHeaderMapper
```

В заголовках допустимы только сериализаторы без контекста (строки, JSON, XML, YAML, bytes, native-классы).
`spring-json`/`spring-xml` в заголовках дают Spring-маппер; `binary-envelope` в заголовках
не поддерживается.

Примеры конфигураций
--------------------

```yaml
topics:
  # Строки по умолчанию — настройка не нужна
  "text-in": { }

  # Целиком через JSON
  "json-in":
    serializer:
      type: json
  "json-out":
    deserializer:
      type: json
      target-class: com.example.kafka.JsonDto

  # По частям: строка в ключе, JSON в значении, Spring-маппер в заголовках
  "json-parts-in":
    serializer:
      key:
        type: string
      value:
        type: json
      headers:
        type: org.springframework.kafka.support.DefaultKafkaHeaderMapper

  # Байты
  "byte-in":
    serializer:
      type: bytes

  # Нативные классы Kafka
  "text-native-in":
    serializer:
      key:
        type: org.apache.kafka.common.serialization.StringSerializer
      value:
        type: org.apache.kafka.common.serialization.StringSerializer

  # Готовый бин сериализатора
  "custom-in":
    serializer:
      bean-ref: myCustomRecordSerializer

  # Готовый бин Serde
  "serde-in":
    serializer:
      bean-ref: customSerde

  # FQCN с параметрами configure
  "configured-in":
    serializer:
      type: com.example.serde.CustomSerializer
      properties:
        custom.format: JSON
```

Если нужен свой формат
----------------------

Если ни один провайдер не подходит, можно написать собственные сериализатор, десериализатор или
провайдер формата — см. [Расширяемость](Extensibility.md).

---
[← На главную](../README.md)
