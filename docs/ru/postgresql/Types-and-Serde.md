Типы и serde
============

[English version](../../en/postgresql/Types-and-Serde.md)

Модуль преобразует значения PostgreSQL в обычные Java/XML-значения, чтобы их можно было сравнивать
в `<diff>`. Для большинства типов достаточно встроенных преобразователей. Для отдельных
колонок можно задать свой serde.

## Встроенные преобразования

| PostgreSQL                                               | Представление в diff / XML                |
|----------------------------------------------------------|-------------------------------------------|
| `text`, `varchar`, `char`                                | `String`                                  |
| `uuid`, `inet`, `xml`, `interval`, диапазоны, `tsvector` | `String`                                  |
| перечисления (`enum`)                                    | `String`                                  |
| `bit`, `varbit`                                          | `String` из `0` и `1`                     |
| `bool`                                                   | `Boolean`                                 |
| `int2`, `smallint`, `smallserial`                        | `Short`                                   |
| `int4`, `integer`, `serial`                              | `Integer`                                 |
| `int8`, `bigint`, `bigserial`                            | `Long`                                    |
| `float4`, `real`                                         | `Float`                                   |
| `float8`, `double precision`                             | `Double`                                  |
| `numeric`, `decimal`                                     | `BigDecimal`; `NaN`/`Infinity` — строками |
| `date`                                                   | `LocalDate`                               |
| `time`                                                   | `LocalTime`                               |
| `timestamp`                                              | `LocalDateTime`                           |
| `timestamptz`                                            | `LocalDateTime` в зоне `DateTimeInit`     |
| `timetz`                                                 | `OffsetTime`                              |
| `json`, `jsonb`                                          | объект, массив или скаляр                 |
| `hstore`                                                 | `Map`                                     |
| `point`                                                  | `Map` `{x, y}` из `Double`                |
| `line`                                                   | `Map` `{a, b, c}` из `Double`             |
| `lseg`                                                   | `List` из двух `Map` `{x, y}`             |
| `box`                                                    | `Map` `{x1, y1, x2, y2}` из `Double`      |
| `path`, `polygon`                                        | `List` точек `{x, y}`                     |
| `circle`                                                 | `Map` `{x, y, radius}` из `Double`        |
| массивы                                                  | `List`, включая вложенные массивы         |
| составные типы                                           | `Map`                                     |
| `bytea`                                                  | `byte[]`; в XML — Base64                  |

Домены раскрываются до базового типа. Если для типа нет специального преобразователя, значение
остаётся строкой.

### Время

`timestamptz` приводится к зоне из `<init type="DateTimeInit">`, либо к UTC, если время в тесте
не задано. В XML значение имеет тип `LocalDateTime`:

```xml
<ts_tz type="LocalDateTime">2026-01-01T10:15:30.123456</ts_tz>
```

`timetz` сохраняет смещение и имеет тип `OffsetTime` (`+04` приводится к `+04:00`). В DBUnit-фикстурах
`timestamptz` без смещения читается в таймзоне JVM; для `timestamptz` и `timetz` указывайте смещение
явно (`2026-01-01 10:15:30+03:00`, `10:15:30+03:00`): `timetz` без смещения загрузить нельзя.
Значения `infinity` и `-infinity` остаются строками.

### JSON и JSONB

`json`/`jsonb` разбираются Jackson-ом. Объект становится map, массив — списком, скаляр — обычным
значением: целые числа — `Integer`/`Long`, дробные — `BigDecimal`.

Если нужен конкретный DTO, укажите `target-class`: значения собираются в этот класс, и типы чисел
определяются полями DTO:

```yaml
columns:
  "[public.events.payload]":
    type: json
    target-class: com.example.EventPayload
```

### Массивы

Массивы представляются `ArrayList`. Поддерживаются многомерные массивы, `NULL`-элементы, кавычки и
экранирование. Нижняя граница массива в diff не отображается — важен порядок элементов.

```xml
<tags type="ArrayList">
    <tags>tag_a</tags>
    <tags>tag_b</tags>
    <tags xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
</tags>
```

### Составные типы

Составной тип (`composite`) превращается в map по именам полей. `NULL`-поля отображаются как `nil`:

```xml
<addr>
    <city xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <zip>220000</zip>
</addr>
```

### Геометрические типы

Геометрические типы — обычные скаляры, а не массивы. У `point`, `line`, `lseg`, `box`, `path`,
`polygon` и `circle` в `pg_type` заполнен `typelem` (так PostgreSQL поддерживает индексацию
координат), но это не массивы, поэтому они не разбираются как массивные литералы.

`point` превращается в `Map` с координатами `Double`:

```xml
<start_location>
    <x type="Double">37.6173</x>
    <y type="Double">55.7558</y>
</start_location>
```

Остальные типы: `line` → `{a, b, c}`, `lseg` → `List` из двух точек, `box` → `{x1, y1, x2, y2}`,
`path` и `polygon` → `List` точек, `circle` → `{x, y, radius}`. Все координаты — `Double`.
Открытый и закрытый `path` дают одинаковый `List`: признак замкнутости в diff не отображается.

Вложенные поля исключаются через `excludedFields`, например `excludedFields: [x]` для колонки
`start_location`. Геометрические значения можно загружать из DBUnit-фикстур текстовыми
литералами — `(3,4)`, `[(1,2),(3,4)]`, `<(1,2),3>`; PostgreSQL разбирает их сам.

### BYTEA

`bytea` декодируется в `byte[]` и в XML показывается в Base64:

```xml
<bin type="byte[]">BAUG</bin>
```

Пустой массив байт выглядит как пустой тег:

```xml
<bin type="byte[]"/>
```

Модуль ожидает стандартный `bytea_output = 'hex'`. При escape-формате значение не декодируется:
конвертер оставляет escape-литерал как `byte[]`, поэтому в XML он выглядит неверно. Используйте
`hex`.

## Свои преобразования для колонок

Настройки serde задаются в `columns` подключения. Ключ — `table.column` или
`schema.table.column`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          columns:
            "[public.spi_values.location]":
              type: my-normalizer
            "[public.serde_values.data]":
              type: json
              target-class: com.example.UserData
            "[public.serde_values.payload]":
              type: string
              binary-envelope: "{VER(1)}{LEN(INT, BE)}{CONTENT}"
```

Способы задать источник (взаимоисключающие):

* `type` без точки — имя зарегистрированного провайдера, например `my-normalizer`;
* `type` с точкой — полное имя класса;
* `bean-ref` — имя готового Spring-бина.

Поля `target-class` и `object-mapper-ref` работают с Jackson-провайдерами (`json`, `xml`, `yaml`) и
только с именованным провайдером в `type`: с `bean-ref` или полным именем класса они недопустимы.
`binary-envelope` накладывается поверх выбранного источника; формат описан в
[бинарных упаковках](../serde/Binary-Envelopes.md).

Для `bytea` сначала выполняется декодирование PostgreSQL, а затем вызывается ваш конвертер. Поэтому
кастомный конвертер для `bytea` получает уже бинарные данные, а не текст `\x...`.

### Свой провайдер

Если нужен новый формат, зарегистрируйте `TestSerdeProviderFactory` как Spring-бин. Для
PostgreSQL контекст — `PostgresColumnSerdeContext`, а роль — `PostgresTypeDescriptor`:

```java
@Component
@Getter
public class PointSerdeProvider implements TestSerdeProviderFactory<ByteBuffer, Object,
        PostgresColumnSerdeContext, PostgresTypeDescriptor, StandardSerdeProperties> {

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;
    private final Class<Object> outputClass = Object.class;
    private final Class<PostgresColumnSerdeContext> contextClass = PostgresColumnSerdeContext.class;
    private final Class<PostgresTypeDescriptor> roleClass = PostgresTypeDescriptor.class;
    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;
    private final String name = "my-normalizer";

    @Override
    public TestSerdeConverter<ByteBuffer, Object, PostgresColumnSerdeContext> create(
            StandardSerdeProperties config, Class<ByteBuffer> inputClass, Class<Object> outputClass,
            Class<PostgresColumnSerdeContext> contextClass, PostgresTypeDescriptor role) {
        return TestSerdeConverter.of(ByteBuffer.class, Object.class, PostgresColumnSerdeContext.class,
                (input, context) -> StandardCharsets.UTF_8.decode(input.duplicate()).toString());
    }
}
```

Если тип PostgreSQL в `create` не нужен, объявите роль `ComponentRole` — как в общих примерах
[расширяемости Serde](../serde/Extensibility.md). В `PostgresColumnSerdeContext` доступны имя таблицы,
имя колонки, SQL-тип и зона времени.

### Приоритет конвертеров

Если для колонки настроен свой конвертер, он считается авторитетным: встроенный конвертер не
подставляется как fallback. Если кастомный конвертер вернул `null`, значение считается `null`.
Запись `columns`, где заданы только `ignore` или `excludedFields`, переопределением не считается:
колонка использует встроенный конвертер.

Если конвертация падает, сообщение содержит таблицу, колонку и SQL-тип:

```text
Failed to convert PostgreSQL column public.events.payload of type jsonb
```

В этом случае проверьте `columns` для этой колонки и соответствие `target-class` реальному JSON.

## Исключения и serde

`ignore: true` исключает колонку из diff ещё до конвертации. `excludedFields` применяется после
конвертации и убирает только указанные вложенные поля: в мапах ключ удаляется, у DTO-объектов поле
становится `null`. Аудит и откат при этом используют полное значение. Колонки первичного ключа
нельзя исключать ни тем, ни другим способом — подготовка metadata завершится ошибкой.

---
[← На главную](../README.md)
