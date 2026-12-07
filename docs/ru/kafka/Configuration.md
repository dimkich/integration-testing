Конфигурация модуля Kafka: Справочник параметров
================================================

[English version](../../en/kafka/Configuration.md)

Настройки Kafka живут под префиксом `integration.testing.kafka`. Настройки подключений и топиков
обычно лежат в `application-test.yml`; настройки контейнера читаются на фазе Spring Cloud bootstrap,
поэтому их нужно размещать в `bootstrap.yml` или `bootstrap-<profile>.yml`. Контейнеры поднимаются
только у тестов, помеченных `@EnableTestKafka`. Настройки трёхуровневые и наследуются сверху вниз:
глобальные → подключение → топик.

Уровни настройки
----------------

```text
integration.testing.kafka.*                          (глобальные значения)
        │
        ▼
integration.testing.kafka.connections.<имя>.*        (настройки подключения)
        │
        ▼
...connections.<имя>.topics.<regex>.*                (настройки конкретного топика)
```

Каждый ключ в `connections` — это логическое подключение. Для него фреймворк создаёт собственные
producer, sniffer-consumer и admin-клиент. Приложение при этом продолжает пользоваться своими
клиентами (например, настроенными через `spring.kafka.bootstrap-servers`).

### Правила наследования

* `ignore` и `ignore-inbound` — примитивы с дефолтами `false`/`true`, поэтому они не наследуются:
  задавайте их на том уровне, где они нужны;
* остальные скалярные значения перекрываются значением дочернего уровня;
* наборы (`excluded-fields`) объединяются;
* `serializer` и `deserializer` сливаются рекурсивно: `type`/`bean-ref` родительского и дочернего
  уровней не смешиваются (два взаимоисключающих способа задать источник), а `key`/`value`/`headers`
  наследуются и сливаются по полям;
* карты `connections` и `topics` не наследуются — их ключи задаются на своём уровне.

Исчерпывающий справочник параметров
-----------------------------------

### Параметры глобального уровня (`integration.testing.kafka.*`)

| Параметр                                | Тип          | По умолчанию | Описание                                                             |
|-----------------------------------------|--------------|--------------|----------------------------------------------------------------------|
| `serializer`                            | объект Serde | не задан     | сериализация отправляемых сообщений по умолчанию                     |
| `deserializer`                          | объект Serde | не задан     | десериализация пойманных сообщений по умолчанию                      |
| `ignore`                                | boolean      | `false`      | исключить топики из захвата сниффером                                |
| `ignore-inbound`                        | boolean      | `true`       | не показывать в проверках сообщения, отправленные самим тестом       |
| `excluded-fields`                       | список строк | не задан     | поля, исключаемые из сравнения сообщений                             |
| `lag-polling-interval-ms`               | long         | `5`          | пауза между проверками лага, мс                                      |
| `lag-polling-timeout-ms`                | long         | `15000`      | сколько всего ждать исчезновения лага, мс                            |
| `readiness-polling-interval-ms`         | long         | `100`        | пауза между проверками готовности ожидаемых consumer-групп, мс       |
| `startup-stabilization-timeout-seconds` | long         | `30`         | ожидание готовности SUT (сниффер + группы) перед проверкой лага, сек |
| `connections`                           | карта        | не задана    | подключения к брокерам                                               |

### Параметры уровня подключения (`integration.testing.kafka.connections.<ИМЯ>.*`)

| Параметр                                          | Тип            | По умолчанию       | Описание                                                                                     |
|---------------------------------------------------|----------------|--------------------|----------------------------------------------------------------------------------------------|
| `bootstrap-servers`                               | строка         | не задан           | адрес внешнего брокера: `host:port` или список через запятую                                 |
| `container`                                       | Container      | не задан           | настройки контейнера брокера; поднимается у тестов с `@EnableTestKafka`, если адрес не задан |
| `properties`                                      | карта          | `{}`               | дополнительные свойства Kafka-клиента (`acks`, `security.protocol`, `sasl.*` и т.д.)         |
| `topics`                                          | карта          | не задана          | настройки топиков; ключ — регулярное выражение                                               |
| `expected-groups`                                 | список строк   | не задан           | consumer-группы SUT, готовности которых ждём перед тестом и в цикле ожидания                 |
| `serializer`, `deserializer`, `excluded-fields`   |                |                    | наследуются от глобального уровня                                                            |
| `ignore`, `ignore-inbound`                        | boolean        | `false` / `true`   | не наследуются: задайте значение на уровне подключения или топика                            |

Подключение без `bootstrap-servers` и без блока `container` поднимает собственный контейнер брокера,
если тест помечен `@EnableTestKafka` (в том числе через мета-аннотацию). Наличие настроек
подключения в `bootstrap.yml` само по себе контейнер не запускает. Задайте `bootstrap-servers`,
чтобы подключиться к внешнему брокеру, или `container.enabled: false` вместе с явным
`bootstrap-servers`. Блок `container` имеет приоритет над `bootstrap-servers`.

### Параметры уровня топика (`integration.testing.kafka.connections.<ИМЯ>.topics.<REGEX>.*`)

| Параметр          | Тип          | По умолчанию | Описание                                                           |
|-------------------|--------------|--------------|--------------------------------------------------------------------|
| `serializer`      | объект Serde | наследуется  | как сериализовать сообщения из `<inboundMessage>`                  |
| `deserializer`    | объект Serde | наследуется  | как десериализовать пойманные сообщения                            |
| `ignore`          | boolean      | `false`      | исключить топик из захвата сниффером; не наследуется               |
| `ignore-inbound`  | boolean      | `true`       | не показывать сообщения, отправленные самим тестом; не наследуется |
| `excluded-fields` | список строк | наследуется  | поля, исключаемые из сравнения                                     |

### Объект Serde (`serializer` и `deserializer`)

Общие поля (`type`, `bean-ref`, `target-class`, `object-mapper-ref`) и правила
выбора источника описаны в [обзоре Serde](../serde/README.md). Поле `binary-envelope` доступно
только внутри `key`/`value`. Здесь — только специфика Kafka:

| Поле                        | Описание                                                                      |
|-----------------------------|-------------------------------------------------------------------------------|
| `key` / `value` / `headers` | отдельные настройки Serde для ключа, значения и заголовков                    |
| `add-type-info-headers`     | `spring-json`/`spring-xml`: добавлять тип в заголовки при сериализации        |
| `use-type-info-headers`     | `spring-json`/`spring-xml`: читать тип из заголовков при десериализации       |
| `trusted-packages`          | `spring-json`/`spring-xml`: пакеты, которым разрешён разбор типов (`*` — все) |

Провайдеры `spring-json` и `spring-xml` можно применять и к отдельным частям: в `key`/`value` они
работают как Spring `JsonSerializer`/`JsonDeserializer` (в `key` используется `__KeyTypeId__`),
в `headers` — как Spring-маппер заголовков (`DefaultKafkaHeaderMapper`).

Для `spring-json`/`spring-xml` поле `object-mapper-ref` указывает на бин `ObjectMapper`/`XmlMapper`.
Если ref не задан, берётся единственный бин нужного типа; при его отсутствии создаётся стандартный
mapper, поэтому отдельный бин не обязателен.

### Допустимые и запрещённые комбинации

| Комбинация                                                            | Результат                                                                             |
|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------|
| `type`/`bean-ref`/`target-class`/`object-mapper-ref` на уровне записи | база для всех частей: вливается в `key`/`value`/`headers`, часть перекрывает по полям |
| `type: json` + `key`/`value`/`headers`                                | можно: база применяется ко всем частям, указанные части её переопределяют             |
| `key`/`value`/`headers` без базы                                      | можно: запись собирается только из компонент                                          |
| `type` (провайдер) + `value`                                          | можно: база дополняет незаданные поля части (например, `binary-envelope`)             |
| `bean-ref` + `type` на одном уровне                                   | нельзя: взаимоисключающие способы задать источник                                     |
| `bean-ref` или полное имя класса + `target-class`/`object-mapper-ref` | нельзя: эти поля к ним не применяются                                                 |
| `binary-envelope` в `serializer`/`deserializer` целиком               | нельзя: конверт накладывается только на части (`key`/`value`)                         |

Неверная комбинация приводит к ошибке при старте контекста, например:

```text
Invalid serializer config at connection[kafka1].topics[order-in]: Both 'beanRef' and 'type' are set on the same serde config. ...
```

В сообщении написано, что именно конфликтует и как исправить конфигурацию.

Сопоставление топиков по регулярному выражению
----------------------------------------------

Ключи `topics` — это регулярные выражения, а не точные имена. Проверяется **полное** совпадение имени
топика с выражением. Правила:

* первое совпавшее выражение выигрывает — важен порядок в файле;
* результат сопоставления кэшируется при первом обращении к топику;
* избегайте перекрывающихся выражений: иначе победитель зависит от порядка в YAML;
* если не совпало ни одно выражение, применяются настройки подключения.

```yaml
topics:
  "order-created": # точное имя
    serializer:
      type: json
  "order-.*": # всё, что начинается с order-
    deserializer:
      type: json
  ".*-events": # всё, что заканчивается на -events
    deserializer:
      type: string
```

Флаги `ignore` и `ignore-inbound`
---------------------------------

`ignore: true` — топик не захватывается сниффером: сообщения приложения из него не попадут в
`<outboundMessage>`. Отправлять сообщения в такой топик из теста при этом можно — `<inboundMessage>`
продолжит работать.

`ignore-inbound: true` (по умолчанию) — из пойманных сообщений исключаются те, которые отправил сам
тест. Это защищает от «эха»: если приложение пересылает или логирует входные сообщения, они не
появятся в проверках. Укажите `false` для подключения-«монитора», если нужно видеть полный поток,
включая отправленное тестом:

```yaml
connections:
  kafka1:
    ignoreInbound: false
    excludedFields:
      - partition
      - offset
      - timestamp
```

Исключение полей (`excluded-fields`)
------------------------------------

Список путей, которые не участвуют в сравнении сообщений. Поддерживаются вложенные пути с точкой:

```yaml
excluded-fields:
  - partition
  - offset
  - timestamp
  - headers.id
  - headers.kafka_offset
```

Чаще всего исключают технические поля: `partition`, `offset`, `timestamp` и служебные заголовки Kafka —
они всегда разные и не относятся к логике теста.

Ожидание готовности SUT (`expected-groups`)
-------------------------------------------

Если контейнеры приложения стартуют асинхронно (например, после старта Spring-контекста), на момент
первого теста consumer-групп SUT на брокере может ещё не быть. Перечислите их в `expected-groups`,
чтобы фреймворк дождался появления групп, их стабилизации и назначения партиций:

```yaml
connections:
  kafka1:
    expected-groups:
      - fix-adapter.input.id
      - fix-adapter.output.id
```

Как это работает:

* `start()` только сбрасывает состояние и никогда не блокируется; готовность ожидается в момент
  ожидания завершения после инициализации теста, поэтому SUT-листенеры, запускаемые инициализацией,
  успевают подняться;
* в каждом шаге стабилизации (`awaitAndCheckActivity()`) фреймворк сначала ждёт до
  `startup-stabilization-timeout-seconds`, пока сниффер получит назначение и каждая ожидаемая группа
  станет готовой — живые участники с назначенными партициями («running + assigned»), — а если группы
  заданы, то и пока все известные группы не перестанут перестраиваться. Если не дождался — тест падает
  с сообщением `Kafka wait completion timeout. expected consumer groups are not ready: ...`;
* только после этого ждётся лаг, до `lag-polling-timeout-ms`. Проверки готовности идут не чаще, чем
  раз в `readiness-polling-interval-ms`;
* пустой или отсутствующий список не блокирует: конкретные группы не требуются, поэтому готовность
  групп не ожидается вовсе — только назначение сниффера и лаг;
* несколько подключений к одному кластеру объединяют свои списки.

Как определяется готовность, зависит от режима:

* `inflight = true` (по умолчанию) — по состоянию клиентов приложения: группа считается готовой,
  когда все её консьюмеры получили партиции, а при ручном `assign` — сразу после назначения.
  Обращений к брокеру нет; группы внешних процессов не видны — для них нужен `inflight = false`;
* `inflight = false` — через Admin API: группа должна быть `STABLE` и иметь живых участников с
  назначенными партициями.

Ограничение режима `inflight = false`: группы, которые назначают партиции вручную
(`@KafkaListener(topicPartitions = ...)`), на брокере видны как `EMPTY` (у них нет участников
группы), поэтому в `expected-groups` их указывать нельзя — ожидание по ним завершится ошибкой. В
`inflight = true` ручной `assign` отслеживается, и такие группы можно указывать.

Реальный брокер в тестах
------------------------

По умолчанию подключение Kafka поднимает собственный контейнер брокера, но только у тестов,
помеченных `@EnableTestKafka`. Настройки контейнера читаются на фазе Spring Cloud bootstrap,
поэтому кладите их в `bootstrap.yml` или `bootstrap-<profile>.yml`:

```yaml
# bootstrap-test.yml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

Голой записи подключения достаточно: контейнер включён по умолчанию, а активирует его
`@EnableTestKafka` на тестовом классе. `container.enabled` — это настройка подключения
(например, `false` для внешнего брокера), а не включатель контейнера.

Контейнер публикует `integration.testing.kafka.connections.kafka1.bootstrap-servers`; этот адрес
используют и приложение, и фреймворк. Режим запуска задаёт `container.mode`:

* не задан — автоопределение по образу: `apache/kafka*` и `confluentinc/cp-kafka` 8.x запускают
  KRaft, `confluentinc/cp-kafka` 7.x — ZooKeeper;
* `zookeeper` — встроенный ZooKeeper и брокер ZooKeeper; прежнее поведение embedded Kafka;
* `kraft` — KRaft-брокер; поддерживаются образы `apache/kafka` и `confluentinc/cp-kafka` 8.x;
* `custom` — образ запускается как есть; `env`, `command` и `wait-log-message` задаёт пользователь.

Если `mode` не задан, а образ не позволяет определить архитектуру (`latest`, digest, неизвестный
образ), контейнер не стартует: в ошибке указано, что нужно задать `mode`. Режим `custom`
автоматически не выбирается.

Наследуются общие настройки Playtika: `enabled`, `docker-image`, `command`, `env`,
`wait-timeout-in-seconds`, `reuse-container`, `attach-container-log` и другие. Специфичные для Kafka
переопределения: `mode`, `port`, `zookeeper-port`, `cluster-id`, `wait-log-message`, `wait-log-times`,
`start-script`.

Внешний брокер настраивается через `container.enabled: false` и явный `bootstrap-servers`.

Полный практический пример конфигурации
---------------------------------------

```yaml
# bootstrap-test.yml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

Тестовый класс должен быть помечен `@EnableTestKafka`; без аннотации контейнер не стартует.

```yaml
# application-test.yml
spring:
  kafka:
    bootstrap-servers: ${integration.testing.kafka.connections.kafka1.bootstrap-servers}

integration:
  testing:
    kafka:
      connections:
        kafka1:
          expected-groups:
            - order-processor
          excluded-fields:
            - partition
            - offset
            - timestamp
            - headers.id
            - headers.kafka_offset
          topics:
            "order-in":
              serializer:
                type: json
            "order-out":
              deserializer:
                type: json
                target-class: com.example.kafka.OrderEvent
            "notification-.*":
              serializer:
                type: spring-json
                add-type-info-headers: true
              deserializer:
                type: spring-json
                use-type-info-headers: true
                trusted-packages: "*"
        monitor:
          bootstrap-servers: ${integration.testing.kafka.connections.kafka1.bootstrap-servers}
          ignoreInbound: false
          excluded-fields:
            - partition
            - offset
            - timestamp
```

---
[← На главную](../README.md)
