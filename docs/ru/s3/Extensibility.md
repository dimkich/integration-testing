Расширяемость S3
================

[English version](../../en/s3/Extensibility.md)

S3 использует общий serde-конвейер фреймворка. Поэтому для нестандартного формата тела
достаточно реализовать публичный интерфейс `SerdeCodec` или зарегистрировать провайдер/адаптер
ядра serde. Менять конфигурацию модуля S3 или писать собственный storage для этого не нужно.

Свой `SerdeCodec`
-----------------

`SerdeCodec<V, C extends TestSerdeContext>` описывает двунаправленное преобразование
«Java-значение ↔ байты»:

```java
package com.example.s3;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

public final class HexSerdeCodec implements SerdeCodec<Object, TestSerdeContext> {

    private static final HexFormat HEX = HexFormat.of();

    @Override
    public Object deserialize(byte[] data, TestSerdeContext context) {
        if (data == null) {
            return null;
        }
        String hex = new String(data, StandardCharsets.US_ASCII);
        return new String(HEX.parseHex(hex), StandardCharsets.UTF_8);
    }

    @Override
    public byte[] serialize(Object object, TestSerdeContext context) {
        if (object == null) {
            return null;
        }
        String hex = HEX.formatHex(String.valueOf(object).getBytes(StandardCharsets.UTF_8));
        return hex.getBytes(StandardCharsets.US_ASCII);
    }
}
```

Кодек должен:

* обрабатывать `null`;
* не менять входной массив;
* быть безопасным для конкурентного использования;
* быть stateless, если он задаётся через FQCN.

### Подключение через `type`

```yaml
keys:
  "[documents/hex/]":
    type: com.example.s3.HexSerdeCodec
```

`type` с точкой — полное имя класса. Spring создаёт кодек сам. Такой кодек создаётся отдельно
для каждого направления (сериализация и десериализация), поэтому состояние в нём хранить нельзя.

### Подключение через `bean-ref`

Если кодеку нужно состояние, конфигурация или зависимости, объявите его Spring-бином:

```java
@Bean
SerdeCodec<Object, TestSerdeContext> prefixSerdeCodec(MyPrefixSettings settings) {
    return new MyStatefulCodec(settings.prefix());
}
```

```yaml
keys:
  "[documents/bean/]":
    bean-ref: prefixSerdeCodec
```

`bean-ref` возвращает готовый бин как есть; `target-class` и `object-mapper-ref` к нему не
применяются. `binary-envelope` работает и с `bean-ref`.

### Контекст и бинарный конверт

S3 вызывает кодек со стандартным `TestSerdeContext`. Если ваш кодек объявляет собственный контекст,
он должен явно поддерживать context-free методы `serialize(Object)` и `deserialize(byte[])` —
иначе вызов из S3 завершится ошибкой.

`binary-envelope` накладывается ядром serde поверх готового кодека. Отдельно реализовывать
упаковку не нужно:

```yaml
keys:
  "[documents/hex-envelope/]":
    type: com.example.s3.HexSerdeCodec
    binary-envelope: '{VER(1)}{LEN(INT, BE)}{CONTENT}'
```

Другие точки расширения serde
-----------------------------

S3 не добавляет собственных фабрик формата: используются общие точки расширения ядра.

| Точка расширения            | Когда нужна                                                              |
|-----------------------------|--------------------------------------------------------------------------|
| `TestSerdeProviderFactory`  | Свой именованный формат, который указывается в `type` без точки          |
| `TestSerdeConverterFactory` | Конвертер, выбираемый по классу конфигурации, а не по имени              |
| `TestSerdeAdapter`          | Готовый нативный сериализатор приложения, который нужно привести к serde |
| `TestSerdeDecoratorFactory` | Общая обёртка над конвертером                                            |
| `BinarySegmentProvider`     | Свой тег в шаблоне `binary-envelope`                                     |

Все они регистрируются как обычные Spring-бины (`@Component` или `@Bean`) и описаны в
[расширяемости Serde](../serde/Extensibility.md).

Например, свой именованный формат можно указать в маске:

```yaml
keys:
  "[documents/custom/]":
    type: my-format
```

Провайдер с именем `my-format` должен быть Spring-бином. Полный пример фабрики приведён в
[расширяемости Serde](../serde/Extensibility.md).

Свои типы для inline-содержимого
--------------------------------

Если в `<content type="Order">` нужно писать собственный класс, зарегистрируйте его в
`TestSetupModule`:

```java
@Bean
TestSetupModule testSetupModule() {
    return new TestSetupModule()
            .addSubTypes(Order.class, "Order");
}
```

После этого объект можно объявлять в XML:

```xml
<object key="orders/order-1.json">
    <content contentType="application/json" type="Order">
        <id>order-1</id>
        <customer>Anton</customer>
    </content>
</object>
```

Регистрация типов, алиасов и клонирования подробно описана в
[конфигурации TestSetupModule](../TestSetupModule.md).

Чего у S3 нет
-------------

В отличие от Redis-модуля, у S3 нет пользовательских точек расширения для доступа к данным,
обработчиков репликации и push-сообщений. Чтение состояния выполняет встроенный snapshot-storage,
а prefetch — внутренняя оптимизация MinIO, а не API расширения. Если нужен принципиально другой
способ чтения S3, это отдельный модуль, а не настройка S3-модуля.

---
[← На главную](../README.md)
