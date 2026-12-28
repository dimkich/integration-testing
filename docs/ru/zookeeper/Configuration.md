Конфигурация ZooKeeper
======================

[English version](../../en/zookeeper/Configuration.md)

Все параметры модуля находятся под префиксом `integration.testing.zookeeper`. Подключения
объявляются в `integration.testing.zookeeper.connections`; имя подключения одновременно
является именем хранилища в `<init name="...">` и `<diff storage="...">`.

Подключения
-----------

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          connect-string: localhost:2181
        zkContainer:
```

Секция `connections` обязательна: без неё per-connection бины не регистрируются. Блок
`container` решает сам: `enabled: true` (по умолчанию) запускает контейнер даже при
заданном `connect-string` или `host`, а `enabled: false` использует внешний endpoint.
Без блока `container` подключение контейнерное, только если не заданы `connect-string` и
`host`; контейнер запускается с образом `zookeeper:3.9.7`.

Глобальные параметры
--------------------

| Параметр                    | Тип     | По умолчанию | Описание                                                                                                              |
|-----------------------------|---------|--------------|-----------------------------------------------------------------------------------------------------------------------|
| `connect-string`            | String  | —            | полная строка подключения `host1:2181,host2:2181/chroot`                                                              |
| `host`                      | String  | —            | хост для `host:port`                                                                                                  |
| `port`                      | Integer | `2181`       | порт клиента                                                                                                          |
| `auth-scheme`               | String  | `digest`     | схема аутентификации                                                                                                  |
| `auth`                      | String  | —            | данные аутентификации `user:password`                                                                                 |
| `session-timeout-ms`        | Integer | `30000`      | таймаут сессии                                                                                                        |
| `connection-timeout-ms`     | Integer | `10000`      | таймаут подключения; также дедлайн запросов и ожидания барьера                                                        |
| `root-path`                 | String  | `/`          | управляемое поддерево                                                                                                 |
| `default-schema`            | Schema  | `string`     | serde данных узла по умолчанию                                                                                        |
| `schemas`                   | Map     | пусто        | схемы по абсолютному нормализованному префиксу пути                                                                   |
| `excluded-fields`           | Set     | пусто        | поля данных, исключаемые из сравнения                                                                                 |
| `collapse-deleted-subtrees` | Boolean | `true`       | сворачивать удаление поддерева в один `delete`                                                                        |
| `watch-changes`             | Boolean | `true`       | отслеживать изменения watch-ем и пропускать полные чтения; создаёт техническую ноду `/.integration-testing-zookeeper` |

### Лимиты пакетов

Блок `batch` задаёт размеры пакетных запросов. Подключение наследует глобальные значения и может
переопределить любое из них. Нулевое или отрицательное значение означает значение по умолчанию.

| Параметр           | По умолчанию | Описание                                         |
|--------------------|--------------|--------------------------------------------------|
| `read-level-paths` | `256`        | путей в одном пакетном чтении уровня             |
| `read-paths`       | `512`        | путей в одном пакетном частичном чтении          |
| `write-operations` | `512`        | операций в одной пакетной записи                 |
| `write-bytes`      | `524288`     | приблизительный размер данных одной записи, байт |

```yaml
integration:
  testing:
    zookeeper:
      batch:
        read-level-paths: 256
        read-paths: 512
        write-operations: 512
        write-bytes: 524288
      connections:
        zk:
          batch:
            write-operations: 256
```

Увеличивайте лимиты только вместе с лимитами сервера; уменьшайте, если сервер отклоняет
слишком большие пакетные запросы.

Параметры подключения
---------------------

Подключение наследует все глобальные параметры и может переопределить любое из них.
Дополнительно доступен блок `container`.

### Контейнер

| Параметр               | Тип     | По умолчанию          | Описание                                        |
|------------------------|---------|-----------------------|-------------------------------------------------|
| `enabled`              | Boolean | `true`                | запускать контейнер; `false` — внешний endpoint |
| `docker-image`         | String  | `zookeeper:3.9.7`     | образ контейнера                                |
| `docker-image-version` | String  | —                     | тег образа                                      |
| `port`                 | Integer | `2181`                | порт клиента внутри контейнера                  |
| `wait-log-message`     | String  | `.*binding to port.*` | regex готовности                                |
| `wait-log-times`       | Integer | `1`                   | число совпавших строк лога                      |

Общие настройки контейнера (`command`, `env`, `label`, `wait-timeout-in-seconds`,
`reuse-container`, `use-pull-always-policy`, `attach-container-log`, `mount-volumes`,
`files-to-include`, `tmp-fs`, `capabilities`, `faketime`) работают так же, как в модулях Redis
и S3.

Контейнер запускается с:

* `ZOO_STANDALONE_ENABLED=true`;
* `ZOO_ADMINSERVER_ENABLED=false`;
* `ZOO_4LW_COMMANDS_WHITELIST=ruok,stat`;
* `ZOO_CFG_EXTRA=zookeeper.extendedTypesEnabled=true` — чтобы SUT мог использовать
  container и TTL-узлы; при нестандартном `port` добавляется `clientPort=<port>`.

`container.faketime` для ZooKeeper по умолчанию не включайте: session timeout и TTL
рассчитываются по реальному времени сервера.

### Публикуемые свойства

После старта контейнер публикует свойства подключения с наивысшим приоритетом:

| Свойство            | Значение            |
|---------------------|---------------------|
| `host`              | хост контейнера     |
| `port`              | mapped-порт клиента |
| `connect-string`    | `host:mappedPort`   |
| `container.enabled` | `true`              |

Приложение может ссылаться на них:

```yaml
spring:
  cloud:
    zookeeper:
      connect-string: ${integration.testing.zookeeper.connections.zk.connect-string}
```

Для внешнего ZooKeeper:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          container:
            enabled: false
          connect-string: zk1:2181,zk2:2181
          session-timeout-ms: 10000
```

Если контейнер отключён, а `connect-string`/`host` не заданы, старт завершится ошибкой.

Несколько подключений
---------------------

Можно описать несколько независимых подключений. Не используйте два подключения к одному
серверу с пересекающимися `root-path`: полные объявления будут удалять узлы друг друга.

Схемы путей
-----------

Схема выбирается по самому длинному префиксу пути; при отсутствии совпадения используется
`default-schema`. Ключ схемы должен быть абсолютным нормализованным путём (ведущий `/`, без
завершающего `/`, `//`, сегментов `.` и `..`); невалидный шаблон падает при старте, а не
молча не совпадает. В YAML ключи с `/` записываются в квадратных скобках:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
          excluded-fields:
            - updatedAt
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/raw]":
              type: bytes
            "[/test/locks]":
              ignore: true
```

Схема — обычный конфиг serde: `type`, `bean-ref`, `target-class`,
`object-mapper-ref`, `binary-envelope`, `excluded-fields`. Поля, не заданные в схеме пути,
наследуются от `default-schema` подключения, затем от глобальной схемы. Все настроенные схемы,
включая ignored, резолвятся при старте контекста: неизвестный `type`, отсутствующий `bean-ref`
или `object-mapper-ref` завершают запуск ошибкой, а не первый тест.

`ignore: true` полностью выводит поддерево из управления: ни снимок, ни очистка, ни
объявление узлов под ним не выполняются. Флаг наследуется так же: схема пути или
`default-schema` без `ignore` получает унаследованное значение, а явный `ignore: false` его
переопределяет. `ignore: true` в `default-schema` скрывает все пути без совпадающей схемы;
явная схема с `ignore: false` возвращает своё поддерево в управление.
Если ignored-поддерево вложено в managed-узел, этот managed-узел нельзя удалить: полная
очистка или объявление, удаляющее родителя, завершится понятной ошибкой
`IllegalStateException`. Держите ignored-корни вне управляемого дерева либо удаляйте такого
родителя вручную.

`root-path`
-----------

`root-path` ограничивает всё: чтение, объявление и удаление. По умолчанию это `/`, то есть
всё дерево, кроме защищённых `/zookeeper` и `/.integration-testing-zookeeper`. В общем
ZooKeeper всегда задавайте отдельное поддерево, например `/test` или namespace приложения.
Пустое значение означает `/`, завершающие `/` отбрасываются; невалидный путь и путь внутри
защищённых поддеревьев отклоняются при старте.

Сам `root-path` не входит в снимок и не удаляется. При объявлении, если его нет, он и все
отсутствующие предки создаются как persistent-родители. Если он ephemeral, объявление
завершится ошибкой.

Полный пример
-------------

```yaml
integration:
  testing:
    zookeeper:
      session-timeout-ms: 15000
      collapse-deleted-subtrees: true
      excluded-fields:
        - updatedAt
      connections:
        zk:
          container:
            docker-image: zookeeper:3.9.7
          root-path: /test
          default-schema:
            type: string
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/locks]":
              ignore: true
```

---
[← На главную](../README.md)
