Конфигурация модуля PostgreSQL
==============================

[English version](../../en/postgresql/Configuration.md)

Настройки хранилища задаются в стандартных файлах Spring Boot (`application.yml`,
`application-test.yml` и т.п.) под префиксом `integration.testing.postgresql`. Контейнеры
запускаются probe-ом до старта Spring по локальной конфигурации: `application*.yml`, локальным
`spring.config.import`, тестовым properties. Удалённые источники на этом проходе не читаются.

Фреймворк открывает собственные JDBC-подключения по этим параметрам. Ему не нужен бин `DataSource`
из приложения, но приложение и тест должны смотреть в одну и ту же базу, иначе diff не увидит
изменения приложения.

## Подключения

Ключ в `connections` — это имя хранилища. Оно используется в XML:

```xml
<init type="SqlStorageSetup" name="dataSource">...</init>
<init type="SqlStorageInit" name="dataSource">...</init>
<diff storage="dataSource">...</diff>
```

Имя может быть любым, например `dataSource`, `orders`, `billing`. Оно не обязано совпадать с именем
бина `DataSource` в приложении.

### Глобальные параметры

Параметры задают значения по умолчанию для всех подключений:

| Параметр      | Тип     | Описание                          | Значение по умолчанию |
|---------------|---------|-----------------------------------|-----------------------|
| `host`        | String  | Хост PostgreSQL                   | не задан              |
| `port`        | Integer | Порт PostgreSQL                   | не задан              |
| `database`    | String  | Имя базы данных                   | не задан              |
| `user`        | String  | Пользователь                      | не задан              |
| `password`    | String  | Пароль                            | не задан              |
| `connections` | Map     | Подключения, ключ — имя хранилища | пусто                 |

Для подключения с контейнером эти поля можно не задавать: после старта контейнер публикует
`host`, `port`, `database`, `user` и `password`. Для внешней базы задайте их в самом подключении:
глобальные значения выбор «контейнер или внешняя база» не меняют.

### Контейнер PostgreSQL

Подключение запускает собственный контейнер PostgreSQL, если у него не задан внешний `host`.
Контейнеры поднимаются только у тестов с `@EnableTestPostgreSQL`.

Объявите подключение в `application.yml` (или `application-<profile>.yml`):

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

По умолчанию используется образ `postgres:16-alpine`, порт `5432`, пользователь `postgresql`,
пароль `letmein` и база `test_db`. Настройки контейнера:

| Параметр               | Тип     | По умолчанию                                         | Описание                                                       |
|------------------------|---------|------------------------------------------------------|----------------------------------------------------------------|
| `enabled`              | Boolean | `true`                                               | включён ли контейнер; `false` — использовать внешний `host`    |
| `docker-image`         | String  | `postgres:16-alpine`                                 | образ контейнера; переопределяет образ по умолчанию            |
| `docker-image-version` | String  | не задана                                            | версия образа, если она задаётся отдельно                      |
| `port`                 | Integer | `5432`                                               | порт PostgreSQL внутри контейнера                              |
| `user`                 | String  | `postgresql`                                         | пользователь, создаваемый контейнером                          |
| `password`             | String  | `letmein`                                            | пароль этого пользователя                                      |
| `database`             | String  | `test_db`                                            | база данных, создаваемая контейнером                           |
| `init-script-path`     | String  | не задан                                             | SQL-файл в classpath, выполняемый при инициализации контейнера |
| `wait-log-message`     | String  | `.*database system is ready to accept connections.*` | regex готовности по логу                                       |
| `wait-log-times`       | Integer | `2`                                                  | сколько строк лога должно совпасть с regex                     |

Общие настройки контейнера (`command`, `env`, `label`, `wait-timeout-in-seconds`,
`reuse-container`, `use-pull-always-policy`, `attach-container-log`, `faketime`, `mount-volumes`,
`files-to-include`, `tmp-fs`, `capabilities`) работают так же, как в других контейнерных модулях.

Чтобы подключиться к внешней базе вместо контейнера, задайте `host` в подключении либо отключите
контейнер явно. Probe видит всю локальную конфигурацию, поэтому внешний `host` достаточно задать
в `application.yml` или профильном файле. Если нужен именно контейнер с нестандартным
endpoint-ом, задайте `container.enabled: false` и `host` в одном месте.

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          container:
            enabled: false
          host: localhost
          port: 5432
          database: test_db
          user: test_user
          password: test_password
```

После старта контейнер публикует свойства подключения с наивысшим приоритетом:

| Свойство            | Описание                                      |
|---------------------|-----------------------------------------------|
| `host`              | хост контейнера                               |
| `port`              | mapped-порт PostgreSQL                        |
| `database`          | база, созданная контейнером                   |
| `user`              | пользователь, созданный контейнером           |
| `password`          | пароль этого пользователя                     |
| `container.enabled` | `true` — подключение использует контейнер     |

На опубликованные свойства можно ссылаться из конфигурации приложения:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${integration.testing.postgresql.connections.dataSource.host}:${integration.testing.postgresql.connections.dataSource.port}/${integration.testing.postgresql.connections.dataSource.database}
  liquibase:
    user: ${integration.testing.postgresql.connections.dataSource.user}
    password: ${integration.testing.postgresql.connections.dataSource.password}
```

Историческое свойство `embedded.postgresql.schema` было именем базы данных. В новой схеме
используется обычное поле `database`; `@EnableTestPostgreSQL` запускает контейнер только из
подключения, объявленного в локальной конфигурации, и не читает `postgresql.properties`.

### Параметры подключения

Каждое подключение может переопределить глобальные значения:

| Параметр               | Тип     | Описание                                              | По умолчанию |
|------------------------|---------|-------------------------------------------------------|--------------|
| `host`                 | String  | Хост PostgreSQL                                       | глобальный   |
| `port`                 | Integer | Порт                                                  | глобальный   |
| `database`             | String  | Имя базы данных                                       | глобальный   |
| `user`                 | String  | Пользователь                                          | глобальный   |
| `password`             | String  | Пароль                                                | глобальный   |
| `container`            | Object  | Настройки контейнера; `null` — контейнер по умолчанию | `null`       |
| `defaultSchema`        | String  | Схема для неквалифицированных имён и ключей diff      | `public`     |
| `batchSize`            | int     | Устарело; используйте `dbunit.batch-size`             | `10000`      |
| `sequenceRestartValue` | long    | Значение `RESTART WITH` для sequence подключения      | `1`          |
| `columns`              | Map     | Настройки отдельных колонок                           | пусто        |

Глобальные значения `host`, `port`, `database`, `user` и `password` — значения по умолчанию. Для
контейнерного подключения их перекрывают опубликованные свойства контейнера, а выбор «контейнер
или внешняя база» решает `host` в самом подключении.

`defaultSchema` влияет на разрешение имён `users`, `orders` и т.п. Если таблицы лежат в другой
схеме, укажите её в `defaultSchema` или используйте полные имена `schema.table`.

Это же значение определяет префикс таблицы в ключах строк `<diff>`: таблицы из
`defaultSchema` используют короткое имя (`users/1`), таблицы из других схем сохраняют схему
(`billing.users/1`).

Пример с двумя подключениями. Контейнер объявляется в `application-test.yml`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

Остальные настройки — в `application-test.yml` (подключение `dataSource` уже объявлено выше):

```yaml
integration:
  testing:
    postgresql:
      connections:
        billing:
          host: db.example.test
          port: 5432
          database: billing
          user: test_user
          password: test_password
          defaultSchema: billing
```

### Перезапуск последовательностей

При сбросе состояния вокруг границ тестов фреймворк выполняет для sequence управляемых таблиц:

```sql
ALTER SEQUENCE <sequence> RESTART WITH <sequenceRestartValue>
```

По умолчанию `sequenceRestartValue` равен `1`. Значение задаётся для всего подключения и
применяется ко всем его sequence.

Есть два типовых способа развести ID фикстур и ID, которые генерирует тестируемая система:

1. В фикстурах ID начинаются с `1000`, а SUT генерирует ID с `1`. Оставьте
   `sequenceRestartValue: 1`.
2. В фикстурах ID начинаются с `1`, а SUT должен генерировать ID с `1000`. Установите
   `sequenceRestartValue: 1000` (или больше).

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          # ...
          sequenceRestartValue: 1000
```

Значение должно быть больше максимального явного ID в фикстурах каждой таблицы. Иначе первый
`INSERT` тестируемой системы может получить уже занятый ID и завершиться ошибкой duplicate key.
Настройка также сдвигает генерируемые ID и ключи в diff, поэтому тесты с абсолютными ID нужно
обновить.

Если отдельной таблице нужно другое значение, переопределите его SQL-запросом в тесте после
автоматического сброса sequence.

### Настройки DBUnit

Настройки DBUnit задаются на двух уровнях и наследуются: модуль
`integration.testing.postgresql.dbunit.*`, затем подключение
`integration.testing.postgresql.connections.<имя>.dbunit.*`. По умолчанию PostgreSQL использует
DBUnit с `qualified-table-names`, `allow-empty-fields` и `batched-statements`, а `batch-size` равен
`10000`. Основные параметры: `allow-empty-fields`, `batched-statements`,
`case-sensitive-table-names`, `qualified-table-names`, `datatype-warning`, `batch-size`,
`fetch-size`, `escape-pattern`, `table-type`, `datatype-factory`, `properties`, а также вложенные
`flat-xml.*` и `replacement.*` (`null-tokens`, `objects`, `substrings`, `strict-replacement`). Свой
`datatype-factory` должен сохранять поддержку PostgreSQL-специфичных типов (json/jsonb, hstore,
массивы, enum и др.).

## Форма diff в XML

Отдельная настройка формы diff не нужна: `<diff>` строится по общим правилам —
операция задаётся тегом `insert`, `update` или `delete`, идентификатор — атрибутом `key`
(см. [Изменения хранилищ](../Storage-Diff.md) и [Данные и diff](Data-and-Diff.md)). Ключ строки
PostgreSQL всегда текстовый (`[schema.]table/pk`; для составного PK значения через запятую, для
таблицы без PK — хеш строки); объектные ключи относятся к мапам внутри значений, если их тип
структурный. Бывшая секция
`integration.testing.storage.storages` с `keyType`, `valueType` и `changeType` не читается: если
она осталась в конфигурации, её можно удалить.

## Настройки колонок

Секция `columns` позволяет переопределить serde и исключить данные из diff. Ключ — это
`table.column` или `schema.table.column`.

В YAML ключ с точками обязательно берите в кавычки и квадратные скобки:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          columns:
            "[public.users.metadata]":
              type: json
              target-class: com.example.UserMetadata
            "[public.users.technical_note]":
              ignore: true
            "[public.events.payload]":
              type: json
              excludedFields:
                - secret
                - metrics.internal
```

Поддерживаются поля:

| Поле                | Тип           | Назначение                                                |
|---------------------|---------------|-----------------------------------------------------------|
| `type`              | String        | Имя провайдера serde или полное имя класса                |
| `bean-ref`          | String        | Имя Spring-бина с готовым сериализатором/десериализатором |
| `target-class`      | String        | Класс значения для `json`/`xml`/`yaml`                    |
| `object-mapper-ref` | String        | Имя бина `ObjectMapper` для Jackson-форматов              |
| `binary-envelope`   | String        | Шаблон бинарного конверта                                 |
| `ignore`            | boolean       | Полностью исключить колонку из diff                       |
| `excludedFields`    | Set\<String\> | Вложенные поля, которые нужно исключить из diff           |

`ignore` исключает колонку только из сравнения. Аудит и откат по-прежнему работают с полным
значением, поэтому такие колонки корректно восстанавливаются.

`excludedFields` удаляет указанные вложенные поля из обоих состояний — «до» и «после». Пути
разделяются точками; правило применяется и к элементам JSON-массивов.

Колонки первичного ключа нельзя указывать в `ignore` или `excludedFields`: они участвуют в
идентификации строки, поэтому при подготовке metadata будет ошибка. Для таблицы без первичного
ключа идентификатором остаётся весь tuple: `ignore` скрывает значение из diff, но изменение
только такой колонки всё равно выглядит как удаление и добавление строки.

Поля serde наследуются от общей конфигурации. Подробности и примеры — в разделе
[Типы и serde](Types-and-Serde.md) и в [общем обзоре Serde](../serde/README.md).

## Требования к окружению

Для работы модуля техническая учётная запись PostgreSQL должна иметь возможность:

* подключаться к нужной базе;
* создавать в схеме служебную таблицу журнала, последовательность, функции и триггеры;
* создавать и удалять триггеры на тестируемых таблицах;
* выполнять `SET session_replication_role` (обычно это право есть только у суперпользователя или
  у роли, которой оно явно выдано);
* выполнять `ALTER SEQUENCE ... RESTART` для последовательностей тестируемых таблиц;
* читать и писать в служебную таблицу журнала.

Если в тестах используются колонки `hstore`, расширение должно быть установлено заранее:

```sql
CREATE EXTENSION IF NOT EXISTS hstore;
```

Модуль ожидает стандартный `bytea_output = 'hex'`. При `bytea_output = 'escape'` значение не
декодируется: конвертер оставляет escape-литерал как `byte[]`, поэтому в XML оно выглядит неверно.
Используйте `hex`.

Служебные таблицы журнала модуля (legacy `_it_audit_log` и таблицы `_it_postgres_journal_*`)
исключаются из метаданных. DBUnit-фикстуры при этом не фильтруются: не добавляйте эти таблицы в
датасет. Не очищайте и не изменяйте их вручную.

`@EnableTestPostgreSQL` активирует контейнеры PostgreSQL, объявленные в локальной конфигурации
(`application.yml`, `application-<profile>.yml`): удалённые источники probe не читает. Для внешней
базы задайте `host` в подключении и при необходимости отключите контейнер через
`container.enabled: false`.

## Полный пример

`application-test.yml` — контейнер:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

`application-test.yml` — настройки хранилища и приложения:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${integration.testing.postgresql.connections.dataSource.host}:${integration.testing.postgresql.connections.dataSource.port}/${integration.testing.postgresql.connections.dataSource.database}
  liquibase:
    user: ${integration.testing.postgresql.connections.dataSource.user}
    password: ${integration.testing.postgresql.connections.dataSource.password}

integration:
  testing:
    postgresql:
      connections:
        dataSource:
          defaultSchema: public
          batchSize: 5000
          columns:
            "[public.documents.content]":
              ignore: true
            "[public.events.payload]":
              type: json
              excludedFields:
                - secret
```

---
[← На главную](../README.md)
