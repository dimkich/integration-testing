Serde и Content-Type в S3
=========================

[English version](../../en/s3/Serde-and-Content-Types.md)

Формат тела объекта S3 выбирается по Content-Type, расширению ключа или явной настройке serde;
атрибут `type` в XML задаёт Java-тип значения, а не формат. Эта страница описывает порядок
выбора, работу с charset и настройку источников.

Как выбирается формат
---------------------

1. **Явный источник в конфигурации.** Если в `content` или в подходящей маске `keys` задан
   `type` или `bean-ref`, используется он. Content-Type и расширение ключа на выбор формата уже
   не влияют.
2. **Структурированный Content-Type.** `application/json`, `application/xml`, `application/yaml`
   и их варианты с суффиксами `+json`/`+xml`/`+yaml`.
3. **Расширение ключа.** Например, `order.json` читается как JSON, `logo.png` — как байты.
4. **Бинарный Content-Type.** `application/octet-stream`, `application/pdf`, `image/*`,
   `font/*`, `application/vnd.*` и другие бинарные типы.
5. **Текст или неизвестный тип.** `text/*` и всё остальное читается как `string`.

Если явный источник не задан, Content-Type и расширение проверяются в указанном порядке.
Структурированный Content-Type важнее расширения, а распознанное расширение — важнее бинарного
Content-Type. Это позволяет читать `order.json`, загруженный как `application/octet-stream`,
как JSON.

### Структурированные Content-Type

| Content-Type                                                                   | Формат |
|--------------------------------------------------------------------------------|--------|
| `application/json`, `text/json`, `*+json`                                      | `json` |
| `application/xml`, `text/xml`, `*+xml`                                         | `xml`  |
| `application/yaml`, `application/x-yaml`, `text/yaml`, `text/x-yaml`, `*+yaml` | `yaml` |

Параметры Content-Type (например, `charset=UTF-8`) при выборе формата игнорируются. `charset`
учитывается отдельно — только для строкового формата.

### Расширения ключа

| Расширения                                                                                                                                          | Формат                                   |
|-----------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------|
| `json`, `xml`, `yaml`, `yml`                                                                                                                        | соответствующий структурированный формат |
| `bin`, `png`, `jpg`, `jpeg`, `gif`, `bmp`, `webp`, `ico`, `tif`, `tiff`, `pdf`, `zip`, `gz`, `tar`, `7z`, `rar`, `jar`, `class`, `exe`, `dll`, `so` | `bytes`                                  |

Расширение берётся из последней точки ключа и сравнивается без учёта регистра. Если точки нет
или ключ заканчивается точкой, расширение не определяется.

### Бинарные Content-Type

К `bytes` относятся:

* `application/octet-stream`, `binary/octet-stream`;
* `application/pdf`, `application/zip`, `application/gzip`, `application/x-gzip`,
  `application/x-tar`, `application/x-7z-compressed`, `application/x-rar-compressed`,
  `application/x-bzip2`, `application/x-xz`;
* `application/wasm`, `application/x-protobuf`, `application/x-msgpack`, `application/cbor`;
* префиксы `image/`, `audio/`, `video/`, `font/`, `application/vnd.`.

Типы с суффиксами `+json`, `+xml` и `+yaml` разбираются как структурированные, даже если
начинаются с одного из этих префиксов.

### Примеры выбора

| Content-Type               | Ключ                | Формат   |
|----------------------------|---------------------|----------|
| `application/json`         | `logo.png`          | `json`   |
| `application/octet-stream` | `orders/order.json` | `json`   |
| `application/pdf`          | `reports/raw`       | `bytes`  |
| `image/png`                | `images/logo`       | `bytes`  |
| `text/csv`                 | `data`              | `string` |
| `application/x-unknown`    | `data`              | `string` |
| не задан                   | `orders/order.json` | `json`   |
| не задан                   | `notes/readme.txt`  | `string` |

Для объекта, который приложение записало без Content-Type, S3 обычно подставляет
`application/octet-stream`. Такой объект без распознанного расширения будет прочитан как `bytes`,
а не как строка. Это самая частая причина неожиданного `type="byte[]"` в diff.

Charset
-------

Charset применяется только к текстовому формату `string`. Если Content-Type задаёт `charset`,
отличный от кодировки по умолчанию (UTF-8 и US-ASCII), текст кодируется и декодируется в этой
кодировке:

```xml
<object key="legacy/message.txt">
    <content contentType="text/plain; charset=windows-1251">Привет</content>
</object>
```

Правила разбора Content-Type:

* поддерживаются параметры после `;`, например `text/plain; foo=bar; charset=windows-1251`;
* значение charset может быть в кавычках: `charset="windows-1251"`;
* пустой charset (`charset=""`) означает UTF-8;
* UTF-8 и US-ASCII не меняют кодировку по умолчанию (UTF-8);
* неизвестная кодировка приводит к ошибке с указанием charset и Content-Type.

Charset влияет и на seed, и на чтение:

* при загрузке текст кодируется в указанной кодировке;
* при чтении байты декодируются в неё же;
* при загрузке сырые байты (`type="byte[]"`) проходят без перекодирования, даже если charset
  указан.

Charset учитывается, только когда итоговый формат — `string`. Если задан `type: json`, `xml`,
`yaml`, `bytes`, `bean-ref` или FQCN, charset из Content-Type игнорируется. Явный `type: string`
charset учитывает.

`binary-envelope` накладывается поверх строкового кодека, поэтому работает и для текста в
non-UTF-8: сначала текст кодируется в нужной кодировке, затем упаковывается в конверт.

Настройка serde
---------------

Serde задаётся на трёх уровнях:

* глобально — `integration.testing.s3.content`;
* для подключения — `connections.<name>.content`;
* для маски ключа — `keys.<prefix>.*`.

| Параметр            | Что делает                                                                           |
|---------------------|--------------------------------------------------------------------------------------|
| `type`              | Имя провайдера (`string`, `json`, `xml`, `yaml`, `bytes`, ...) или FQCN              |
| `bean-ref`          | Имя готового Spring-бина источника                                                   |
| `target-class`      | Класс значения для Jackson-провайдеров                                               |
| `object-mapper-ref` | Имя бина маппера (`ObjectMapper`, `XmlMapper`, `YAMLMapper`) для Jackson-провайдеров |
| `binary-envelope`   | Шаблон бинарной упаковки вокруг источника                                            |

`type` без точки — имя зарегистрированного провайдера. `type` с точкой — полное имя класса
источника, включая реализацию `SerdeCodec`. `bean-ref` и `type` взаимоисключающие на одном
уровне.

`target-class` и `object-mapper-ref` работают только с провайдером — явным (`type`) или выбранным
по Content-Type/расширению. Для `bean-ref` и FQCN они не применяются: такая конфигурация
отклоняется при старте. `binary-envelope` — исключение: конверт накладывается на любой источник.

Если источник не задан, формат определяется по Content-Type и ключу, как описано выше. Если
ничего не распознано, используется `string`.

Кодек, заданный через FQCN, создаётся отдельно для каждого направления. Такой кодек должен быть
stateless; stateful-кодек задавайте через `bean-ref`. S3 вызывает кодек со стандартным контекстом
`TestSerdeContext`: объявляйте кодек как `SerdeCodec<Object, TestSerdeContext>`. Кодек с
собственным типом контекста в S3 не поддерживается. Подробнее —
в [Расширяемости](Extensibility.md).

Примеры
-------

### JSON по Content-Type

Если объект уже имеет `application/json`, дополнительная настройка не нужна:

```xml
<object key="orders/order-1.json">
    <content contentType="application/json" type="LinkedHashMap">
        <id>order-1</id>
        <customer>Anton</customer>
    </content>
</object>
```

### JSON с типом и своим ObjectMapper

```yaml
keys:
  "[documents/orders/]":
    type: json
    target-class: com.example.Order
    object-mapper-ref: camelCaseObjectMapper
```

`target-class` задаёт класс, в который десериализуется значение; на сериализацию он не влияет.
`object-mapper-ref` выбирает конкретный маппер; без него берётся единственный подходящий бин или
стандартный mapper.

### Бинарные объекты

```yaml
keys:
  "[documents/images/]":
    type: bytes
```

В XML такие значения пишутся как `type="byte[]"` в Base64.

### Бинарный конверт

```yaml
keys:
  "[documents/envelope/]":
    type: json
    binary-envelope: '{VER(1)}{LEN(INT, BE)}{CONTENT}'
```

Шаблон и доступные теги описаны в
[Бинарных упаковках](../serde/Binary-Envelopes.md).

### Текст в явной кодировке

```yaml
keys:
  "[documents/legacy/]":
    type: string
```

Content-Type объекта при этом задаёт charset:

```xml
<insert key="documents/legacy/message.txt"
        contentType="text/plain; charset=windows-1251">Привет</insert>
```

Диагностика
-----------

| Ошибка                                                       | Причина и решение                                                                                                                      |
|--------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| `Unknown serde provider [x] ...`                             | Провайдера с таким именем нет для этой конфигурации (или он доступен только с другой). Проверьте `type` и список провайдеров в ошибке. |
| `Both 'beanRef' and 'type' are set on the same serde config` | Оставьте только один источник.                                                                                                         |
| `Field 'targetClass'/'objectMapperRef' has no effect ...`    | Эти поля нельзя сочетать с `bean-ref` или FQCN.                                                                                        |
| `Unsupported charset '...' in content type '...'`            | Укажите существующую кодировку или уберите параметр charset.                                                                           |
| `No converter for [...]`                                     | Источник не создал конвертер для одного из направлений (чтение или запись). Проверьте `type`/`bean-ref`.                               |

Общие ошибки serde и наследование настроек описаны в
[обзоре Serde](../serde/README.md).

---
[← На главную](../README.md)
