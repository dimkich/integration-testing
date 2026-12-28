Данные и diff
=============

[English version](../../en/postgresql/Data-and-Diff.md)

Тест с PostgreSQL обычно состоит из двух частей:

1. **Подготовка.** В `<init>` вы создаёте схему, загружаете DBUnit-датасет и при необходимости
   выполняете SQL.
2. **Проверка.** В `<diff>` вы описываете, какие строки и колонки должны измениться после
   вызова кода приложения.

## SqlStorageSetup

`SqlStorageSetup` настраивает хранилище для своей области действия: объявление в контейнере действует
на все вложенные кейсы. В нём выполняются SQL-файлы, inline SQL и регистрируются датасеты.

```xml
<init type="SqlStorageSetup" name="dataSource">
    <sqlFilePath>schema.sql</sqlFilePath>
    <sql>ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(255)</sql>
    <dbUnitPath>db-data.xml</dbUnitPath>
    <dbUnitPath format="json">db-data.json</dbUnitPath>
</init>
```

| Атрибут/элемент | Описание                                                                                                           |
|-----------------|--------------------------------------------------------------------------------------------------------------------|
| `name`          | Имя подключения из `integration.testing.postgresql.connections`                                                    |
| `sqlFilePath`   | Пути к SQL-файлам на classpath; выполняются по порядку                                                             |
| `sql`           | Inline SQL-запросы; выполняются после `sqlFilePath`                                                                |
| `dbUnitPath`    | Пути к датасетам; текст элемента — путь на classpath, `format` — формат (по умолчанию `humanXml`); можно повторять |

`dbUnitPath` только регистрирует датасеты. Данные из них загружаются позже через
`SqlStorageInit` с `tablesToLoad` или `loadAllTables="true"`. Форматы можно смешивать в одном
`SqlStorageSetup`.

DDL лучше выполнять именно в `SqlStorageSetup`: при изменении SQL модуль сбрасывает кэш метаданных
и заново читает структуру таблиц.

## SqlStorageInit

`SqlStorageInit` готовит состояние перед конкретным кейсом или частью теста.

```xml
<!-- Загрузить таблицу users из DBUnit-датасета -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToLoad>users</tablesToLoad>
</init>

<!-- Очистить orders и загрузить users -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToClear>orders</tablesToClear>
    <tablesToLoad>users</tablesToLoad>
</init>

<!-- Загрузить все таблицы датасета -->
<init type="SqlStorageInit" name="dataSource" loadAllTables="true"/>

<!-- Выполнить SQL после загрузки данных -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToLoad>users</tablesToLoad>
    <sql>UPDATE users SET name = 'Init' WHERE id = 1</sql>
</init>
```

| Атрибут/элемент  | Описание                                            |
|------------------|-----------------------------------------------------|
| `name`           | Имя подключения                                     |
| `tablesToClear`  | Таблицы, которые нужно очистить                     |
| `tablesToLoad`   | Таблицы, которые нужно загрузить из DBUnit-датасета |
| `loadAllTables`  | `true` — загрузить все таблицы из датасета          |
| `sql`            | SQL-запросы, выполняемые после очистки и загрузки   |

Если таблица указана и в `tablesToClear`, и в `tablesToLoad`, она будет загружена из датасета.
`tablesToClear` без `tablesToLoad` оставляет таблицу пустой.

Загрузка таблицы заменяет её содержимое: старые строки удаляются, затем вставляются строки датасета.

Список таблиц можно указывать через запятую. Полные имена (`public.users`) нужны, если таблицы с
одинаковым именем есть в разных схемах.

## Датасеты

Датасет задаётся элементом `<dbUnitPath>`: текст элемента — путь на classpath, атрибут `format` —
имя формата. Элемент можно повторять; без `format` используется `humanXml`.

| `format`   | Формат                                                                                                       |
|------------|--------------------------------------------------------------------------------------------------------------|
| `humanXml` | Текущий читаемый XML: таблица — тег, строка — повторение тега, колонки — вложенные теги                      |
| `flatXml`  | DBUnit Flat XML: значения колонок в атрибутах строки                                                         |
| `xml`      | DBUnit XML: `<dataset><table name="..."><column>...</column><row><value>...</value></row></table></dataset>` |
| `yaml`     | DBUnit YAML: `таблица -> массив строк`                                                                       |
| `json`     | DBUnit JSON: `{"таблица": [строки]}`                                                                         |
| `csv`      | DBUnit CSV: каталог с `table-ordering.txt` и `<таблица>.csv`                                                 |
| `xls`      | DBUnit Excel: листы книги — таблицы; требует Apache POI в classpath                                          |

Формат указывается атрибутом `format`: без него используется `humanXml`, пустой `format=""` —
ошибка. Для CSV `format="csv"` задаёт каталог с `table-ordering.txt`.

### humanXml

Текущий кастомный XML: таблица — отдельный тег, строка — повторение этого тега, колонки —
вложенные теги:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <users>
        <id>1</id>
        <name>Alice</name>
        <email>alice@example.com</email>
    </users>
    <users>
        <id>2</id>
        <name>Bob</name>
        <email>bob@example.com</email>
    </users>

    <documents>
        <id>100</id>
        <status>NEW</status>
        <!-- NULL в БД; пустой тег означал бы пустую строку. -->
        <content null="true"/>
    </documents>
</dataset>
```

Особенности `humanXml`:

* `null="true"` задаёт SQL `NULL`; пустой тег — пустую строку.
* Порядок полей в строке не важен. Колонки таблицы — объединение всех полей по всем строкам
  в порядке первого появления; пропущенное в строке поле равно `NULL`.
* Дубликат поля в одной строке — ошибка.
* `DOCTYPE`, внешние сущности и внешний DTD не поддерживаются: документ с `<!DOCTYPE ...>`
  отклоняется при разборе. Те же ограничения действуют для XML, который читают миграции
  (см. [Миграция на 0.4.0](../Migration.md)).

### flatXml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <users id="1" name="Alice" email="alice@example.com"/>
    <users id="2" name="Bob"/>
</dataset>
```

Отсутствующий атрибут — `NULL`, пустой атрибут — пустая строка. Колонки собираются по всем строкам
в порядке первого появления (column sensing включён по умолчанию; при
`flat-xml.column-sensing: false` колонки, которых нет в первой строке, игнорируются с
предупреждением).

### xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <table name="users">
        <column>id</column>
        <column>name</column>
        <column>email</column>
        <row>
            <value>1</value>
            <value>Alice</value>
            <value></value>
        </row>
        <row>
            <value>2</value>
            <value>Bob</value>
            <null/>
        </row>
    </table>
</dataset>
```

Колонки перечисляются явно; `<null/>` задаёт SQL `NULL`, пустой `<value/>` — пустую строку.

### yaml и json

```yaml
users:
  - id: 1
    name: Alice
    data:
      active: true
  - id: 2
    name: Bob
    data: null
  - id: 3
    name: Carol
```

```json
{
  "users": [
    {"id": 1, "name": "Alice", "data": {"active": true}},
    {"id": 2, "name": "Bob", "data": null},
    {"id": 3, "name": "Carol"}
  ]
}
```

Корень — объект `таблица -> массив строк`. Правила для `yaml` и `json`:

* `null` и отсутствующее поле — SQL `NULL`; пустая строка `""` остаётся пустой строкой.
* Числа и boolean приводятся к типу колонки PostgreSQL.
* Вложенные объекты и массивы сериализуются компактным JSON-текстом и подходят для `json`/`jsonb`.
* Колонки таблицы — объединение полей всех строк в порядке первого появления.

### csv

CSV-датасет — каталог на classpath с файлом `table-ordering.txt` и CSV-файлами таблиц. В
`table-ordering.txt` перечислены имена таблиц (по одному на строку) в порядке загрузки; каждая
таблица лежит в `<таблица>.csv`, первая строка файла — заголовки колонок:

```text
datasets/users/
    table-ordering.txt
    users.csv
```

```csv
id,name,email
1,Alice,
2,Bob,null
```

Значение `null` задаёт SQL `NULL`, пустая ячейка — пустую строку. Имя таблицы берётся из имени
файла; каталог указывается как `<dbUnitPath format="csv">datasets/users</dbUnitPath>`.

### xls

Книга Excel: листы — таблицы, первая строка листа — заголовки колонок. Для формата нужна
библиотека Apache POI в classpath; без неё загрузка `xls` завершается ошибкой.

### Свой формат

Пользовательский формат добавляется Spring-бином, реализующим `DatasetReader`:

```java
@Bean
DatasetReader myDatasetReader() {
    return new DatasetReader() {
        @Override
        public String getFormat() {
            return "myFormat";
        }

        @Override
        public IDataSet read(Resource resource) throws DataSetException, IOException {
            ...
        }
    };
}
```

В тесте формат указывается по имени:

```xml
<dbUnitPath format="myFormat">db-data.my</dbUnitPath>
```

Имя формата сравнивается без учёта регистра. Если оно совпадает со встроенным или другим
пользовательским форматом, загрузка контекста завершается ошибкой.

### Значения колонок

Значения колонок во всех форматах записываются как PostgreSQL-литералы:

```xml
<dataset>
    <!-- Массив -->
    <advanced>
        <id>500</id>
        <tags>{tag_x,tag_y}</tags>
    </advanced>

    <!-- JSON -->
    <advanced>
        <id>501</id>
        <data>{"version": 5, "active": true}</data>
    </advanced>

    <!-- hstore -->
    <datatypes>
        <id>1</id>
        <hs>"k1"=>"v1, with comma", "k2"=>"a:b:c"</hs>
    </datatypes>

    <!-- timestamptz с явным смещением -->
    <datatypes>
        <id>2</id>
        <ts_tz>2026-01-01 10:15:30.123456+03:00</ts_tz>
    </datatypes>
</dataset>
```

Общие особенности:

* Массивы задаются текстовым литералом PostgreSQL, например `{a,b}` (в JSON/YAML — строкой).
  Элементы могут содержать запятые, кавычки и `NULL`.
* `json`/`jsonb` и `hstore` передаются как текст и разбираются PostgreSQL. В JSON/YAML вложенные
  объекты и массивы автоматически превращаются в JSON-текст.
* `bit`/`varbit` задаются строкой из `0` и `1`.
* `timestamptz` без смещения читается в таймзоне JVM; для `timestamptz` и `timetz` указывайте
  смещение явно (`2026-01-01 10:15:30+03:00`, `10:15:30+03:00`): `timetz` без смещения загрузить
  нельзя.
* Identity-колонки обычно не указываются: PostgreSQL сгенерирует значение сам.
* Для `hstore` нужно установить расширение `hstore`.

## `<diff>`

`<diff>` описывает изменения после выполнения теста. Атрибут `storage` задаёт имя хранилища
(`storage="dataSource"`), внутри — записи: строки таблиц. Запись всегда имеет один атрибут `key`,
а операция задаёт тег элемента: `insert`, `update` или `delete`.

Поля записи выводятся в порядке колонок таблицы (`CREATE TABLE` или `ALTER TABLE ... ADD COLUMN`),
а не по алфавиту.

Остальные правила — общие для всех хранилищ, они собраны в разделе
[Изменения хранилищ](../Storage-Diff.md). Особенности PostgreSQL: `hstore` выводится с
отсортированными ключами (PostgreSQL не гарантирует порядок его полей), `json` — в порядке
документа, `jsonb` — в том порядке, в котором его вернул PostgreSQL.

### Вставка

При вставке показывается вся новая строка:

```xml
<diff storage="dataSource">
    <insert key="users/100">
        <id type="Integer">100</id>
        <name>Ivan</name>
        <email>ivan@example.com</email>
    </insert>
</diff>
```

### Обновление

При обновлении показываются только изменённые колонки:

```xml
<diff storage="dataSource">
    <update key="users/1">
        <name>Ivan Updated</name>
    </update>
</diff>
```

### Удаление

У удалённой строки тела нет, только ключ:

```xml
<diff storage="dataSource">
    <delete key="users/1"/>
</diff>
```

Значения `json`/`jsonb`, `hstore` и составных типов — мапы: они диффятся по ключам. Массивы
выводятся целиком при любом изменении. Та же логика работает на любой глубине: изменившееся поле —
тег или `update key`, добавленное — `insert key`, удалённое — `delete key`.

### Ключи строк

Если у таблицы есть первичный ключ, ключ строки имеет вид `[schema.]table/значение`:

```text
users/1
orders/42
billing.invoices/7
```

Для составного первичного ключа значения добавляются через запятую:

```text
orders/1,2
```

Часть ключа, относящаяся к таблице, зависит от `defaultSchema`: таблица из `defaultSchema`
записывается без схемы (`users/1`), таблица из другой схемы — с префиксом
(`billing.invoices/7`). Неквалифицированные имена в конфигурации и фикстурах разрешаются
в `defaultSchema`; для таблицы из другой схемы используйте `schema.table`.

Если первичного ключа нет, строка идентифицируется первыми 16 hex-символами SHA-256 от содержимого
строки:

```text
nokey_data/20e4a4ea34a19357
```

В таблице без первичного ключа обновление выглядит как удаление старой строки и добавление
новой. Если такие diff'ы неудобны, добавьте первичный ключ.

Символы `/`, `,` и `%` внутри частей ключа экранируются как `%2F`, `%2C` и `%25`, поэтому
ключ всегда однозначно разбирается.

### Несколько частей теста

Внутри одного кейса `<diff>` можно указывать у каждой `<test type="Part">`. Diff каждой
части считается относительно состояния после предыдущей части:

```xml
<test type="Case" name="Accumulated changes between parts">
    <init type="SqlStorageInit" name="dataSource">
        <tablesToClear>users</tablesToClear>
    </init>

    <test type="Part" name="Insert">
        <!-- ... -->
        <diff storage="dataSource">... insert ...</diff>
    </test>

    <test type="Part" name="Update">
        <!-- ... -->
        <diff storage="dataSource">... update ...</diff>
    </test>

    <test type="Part" name="Delete">
        <!-- ... -->
        <diff storage="dataSource">... delete ...</diff>
    </test>
</test>
```

Если одна и та же строка несколько раз изменилась в пределах одной части, diff показывает
итоговое состояние относительно начала части. Вставка с последующим удалением не даёт записи в diff.

### Что не попадает в diff

* Изменения, выполненные подготовкой (`SqlStorageSetup`, `<sql>` из `SqlStorageInit` и загрузка
  датасета): diff показывает только изменения, сделанные приложением.
* Колонки с `ignore: true`.
* Вложенные поля, перечисленные в `excludedFields`.
* Технические таблицы модуля.
* Изменения, которые не прошли через триггеры PostgreSQL (например, при
  `session_replication_role = 'replica'` или отключённых триггерах).

Сами значения колонок и настройки serde описаны в разделе [Типы и serde](Types-and-Serde.md).

---
[← На главную](../README.md)
