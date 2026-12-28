Расширяемость serde
===================

[English version](../../en/serde/Extensibility.md)

Ядро serde расширяется пятью точками: фабрика провайдера формата, фабрика конвертеров для класса
конфига, адаптер, декоратор конвертера и свои теги бинарной упаковки (см. «Свои теги бинарной
упаковки» ниже). Все они регистрируются как обычные Spring-бины (`@Component` или `@Bean`) и
подхватываются по своим дженерикам.

Свой формат (`TestSerdeProviderFactory`)
----------------------------------------

Фабрика провайдера создаёт конвертер `вход → выход` для запрошенной пары типов и регистрируется под
собственным именем — это имя указывается в `type`:

```java
package com.example.serde;

import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.TestSerdeProviderFactory;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.Base64;

@Component
@Getter
public class Base64SerdeProvider implements TestSerdeProviderFactory<ByteBuffer, Object, TestSerdeContext,
        ComponentRole, StandardSerdeProperties> {

    private final Class<ByteBuffer> inputClass = ByteBuffer.class;
    private final Class<Object> outputClass = Object.class;
    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;
    private final String name = "base64";

    @Override
    public TestSerdeConverter<ByteBuffer, Object, TestSerdeContext> create(StandardSerdeProperties config,
                                                                           Class<ByteBuffer> inputClass,
                                                                           Class<Object> outputClass,
                                                                           Class<TestSerdeContext> contextClass,
                                                                           ComponentRole role) {
        return TestSerdeConverter.of(inputClass, outputClass, contextClass, (input, context) ->
                input == null ? null
                        : new String(Base64.getDecoder().decode(TestSerdeConverter.toByteArray(input)),
                                StandardCharsets.UTF_8));
    }
}
```

```yaml
"order-out":
  deserializer:
    value:
      type: base64
```

Бинарная сторона контракта
--------------------------

Бинарная сторона любого конвертера — `java.nio.ByteBuffer`:

* сериализатор возвращает буфер, готовый к чтению: `position` стоит на первом байте полезной
  нагрузки, `limit` — на конце; `null` означает tombstone;
* десериализатор читает остаток буфера (`position..limit`) и не должен менять его позицию;
  первым делом сделайте `input.slice()` или `input.duplicate()` и работайте с представлением;
* не рассчитывайте, что данные начинаются с нулевой позиции: используйте `remaining()`;
* для преобразований используйте статические хелперы `ByteBuffer.wrap(byte[])` и
  `TestSerdeConverter.toByteArray(ByteBuffer)`. `toByteArray` всегда делает защитную копию
  остатка буфера и не меняет его позицию.

Доменное значение формата `bytes` остаётся `byte[]`: это значение предметной области, а не
транспорт. Поэтому в XML тестов по-прежнему пишется `type="byte[]"`, а `ByteBuffer` живёт только
внутри serde-конвейера.

Правила:

* фабрика должна быть Spring-бином: если ваш тестовый пакет не попадает в сканирование, объявите
  её через `@Bean` в конфигурации теста;
* провайдер выбирается по паре «имя + класс конфига»: провайдер, зарегистрированный для подкласса
  конфига, не виден его предкам. Кандидаты упорядочены по специфичности класса конфига (подкласс
  специфичнее предка), и если провайдер подкласса не подошёл по направлению/роли/контексту,
  рассматриваются провайдеры предков — так же, как fallback у адаптеров;
* имена провайдеров сравниваются точно, с учётом регистра; два провайдера с одинаковыми именем,
  конфигом, направлением (`getInputClass()`/`getOutputClass()`) и ролью не конфликтуют, а образуют
  цепочку fallback-ов, как адаптеры: порядок задаётся специфичностью, при полном равенстве —
  порядком бинов (`@Order`);
* `getInputClass()`/`getOutputClass()` описывают пару типов провайдера: пара сопоставляется
  полиморфно (принцип подстановки Лисков) — объявленный вход должен быть супертипом запрошенного
  входа, а объявленный выход — подтипом запрошенного выхода; `null` означает «любой тип» и
  допустим только у реально универсальных компонентов. Свободную (data) сторону объявляйте как
  `Object`: запросы к значению и ключу приходят с `Object` на свободной стороне. Конкретный тип
  допустим только для источников с конкретным типом запроса (например, заголовки Kafka —
  `MultiValueMap → Headers`). Собирайте конвертер через `TestSerdeConverter.of(...)` с типами запроса —
  тогда он по построению удовлетворяет запросу; если пара `null/null` делает провайдера
  двунаправленным, проверяйте запрошенное направление в `create` и возвращайте `null`, когда пара
  не поддерживается;
* вернув не-`null` конвертер, провайдер обязан удовлетворять запросу (`satisfies`): конвертер
  может объявлять вход шире, а выход уже запрошенных; иначе ядро бросает
  `IllegalArgumentException` — это признак неверно написанного провайдера. `null` —
  единственный способ сказать «не моё»;
* контекст (`C`) — часть контракта: при запросе с несовместимым контекстом конвертер не будет
  выбран. Если данные транспорта не нужны, объявляйте `TestSerdeContext`: он подходит для любого
  запроса, включая заголовки и части записи. Контекст платформы (например, `KafkaSerdeContext`, из
  которого доступны тема и заголовки сообщения) объявляйте, только если он действительно нужен;
* роль (`R`) — тоже часть контракта: платформенный enum можно проверять в `create`, чтобы
  вернуть разный конвертер для разных слотов источника (см. «Роли компонентов»);
* `P` должен реализовать `ProviderProperties`; `StandardSerdeProperties` уже реализует его;
* бинарный конверт накладывает ядро декораторами (`BinaryEnvelopeSerializerDecorator`/
  `BinaryEnvelopeDeserializerDecorator`) поверх готового конвертера — сама фабрика его не оборачивает.

Своя фабрика конвертеров (`TestSerdeConverterFactory`)
------------------------------------------------------

Фабрика выбирается по классу конфига, а не по имени в `type`, — например, когда у конфига вообще
нет `type`. Контракт — `TestSerdeConverterFactory<I, O, C, R, P>`; возвращается конвертер для
запрошенной пары типов.

```java
@Component
@Getter
public class MySerdeFactory
        implements TestSerdeConverterFactory<Object, Object, TestSerdeContext, ComponentRole, MySerdeProperties> {

    @Nullable
    private final Class<Object> inputClass = null;
    @Nullable
    private final Class<Object> outputClass = null;
    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<MySerdeProperties> propertiesClass = MySerdeProperties.class;

    @Override
    public TestSerdeConverter<Object, Object, TestSerdeContext> create(MySerdeProperties config,
                                                                       Class<Object> inputClass,
                                                                       Class<Object> outputClass,
                                                                       Class<TestSerdeContext> contextClass,
                                                                       ComponentRole role) {
        // создайте конвертер по полям config
        return TestSerdeConverter.of(inputClass, outputClass, contextClass,
                (input, context) -> convert(config, input));
    }
}
```

Правила:

* фабрика выбирается по классу конфига или ближайшему предку: `ConverterManager` обходит цепочку
  суперклассов и интерфейсов;
* `getInputClass()`/`getOutputClass()` объявляют направление компонента: пара сопоставляется
  полиморфно (принцип подстановки Лисков) — объявленный вход должен быть супертипом запрошенного
  входа, а объявленный выход — подтипом запрошенного выхода; `null` — «любой тип». Для компонента,
  умеющего оба направления, объявляйте `null/null`, а конкретную пару проверяйте в `create`,
  возвращая `null` для неподдерживаемых запросов;
* если `create` вернул не-`null` конвертер, он обязан удовлетворять запросу (`satisfies`):
  конвертер может объявлять вход шире, а выход уже запрошенных; иначе ядро бросает
  `IllegalArgumentException` — это признак неверно написанной фабрики. `null` —
  единственный способ сказать «не моё»;
* `P` может быть собственным POJO, реализующим `TestSerdeProperties`, и не расширять
  `StandardSerdeProperties`;
* на один класс конфига может быть несколько фабрик: они различаются направлением, ролью и
  контекстом и образуют цепочку fallback-ов — побеждает первая, вернувшая не-`null` (`null` —
  «не моё»); при полном равенстве специфичности сохраняется порядок бинов;
* декорация (бинарный конверт) — тоже задача ядра, а не фабрики.

Свой адаптер (`TestSerdeAdapter`)
---------------------------------

Адаптер — мост от уже разрешённого нативного источника к конвертеру `вход → выход`:
`TestSerdeAdapter<S, I, O, C, R, P>` превращает нативный бин (например, Kafka `Serializer` или
Spring Data `RedisSerializer`) в `TestSerdeConverter`.

Общие правила выбора:

* кандидаты упорядочены по специфичности: подтип источника идёт раньше предка, конкретная пара
  вход/выход — раньше `null`, явная роль — раньше класса роли, а класс роли — раньше универсальной
  компоненты;
* пара вход/выход сопоставляется полиморфно, как у провайдеров и фабрик: объявленный вход должен
  быть супертипом запрошенного входа, а объявленный выход — подтипом запрошенного выхода;
* если источник уже является подходящим `TestSerdeConverter`, он используется как есть, без
  адаптеров;
* первый адаптер, вернувший не-`null`, побеждает. `null` означает «не моё», и менеджер пробует
  следующий; исключение из адаптера прерывает разрешение;
* порядок кандидатов детерминированный: специфичность (роль, источник, класс конфига, вход, выход,
  контекст); несравнимые классы конфига, входа, выхода и контекста упорядочиваются по числу
  супертипов; при полном равенстве (в том числе у несравнимых классов источника) сохраняется
  порядок бинов, переданных менеджеру;
* роль адаптера (`getRole()`/`getRoleClass()`) участвует в отборе: явная роль побеждает класс роли,
  класс роли побеждает универсальный адаптер, а запрос без роли видит только универсальные адаптеры;
* несколько адаптеров на одну тройку образуют не конфликт, а последовательность fallback-ов;
* для конфига, не расширяющего `StandardSerdeProperties`, указывайте `TestSerdeProperties` или
  точный класс — адаптер для `StandardSerdeProperties` к такому конфигу не применяется.

Пример (нативный сериализатор → конвертер ядра):

```java
@Component
@Getter
public class NativeSerializerToCoreAdapter implements TestSerdeAdapter<
        NativeSerializer, Object, ByteBuffer, TestSerdeContext, ComponentRole, StandardSerdeProperties> {

    private final Class<NativeSerializer> sourceClass = NativeSerializer.class;
    private final Class<Object> inputClass = Object.class;
    private final Class<ByteBuffer> outputClass = ByteBuffer.class;
    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    @Override
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> adapt(
            NativeSerializer source, StandardSerdeProperties properties,
            Class<Object> inputClass, Class<ByteBuffer> outputClass, Class<TestSerdeContext> contextClass,
            ComponentRole role) {

        if (!ByteBuffer.class.equals(outputClass)) {
            return null;
        }
        return TestSerdeConverter.of(inputClass, outputClass, contextClass,
                (input, context) -> ByteBuffer.wrap(source.serialize(input)));
    }
}
```

Конкретные примеры — на страницах платформ: [Redis](../redis/Extensibility.md) (адаптер кастомного
сериализатора), [S3](../s3/Extensibility.md) (свой `SerdeCodec`), [Kafka](../kafka/Extensibility.md)
(свои конвертеры частей и провайдер формата).

Роли компонентов (`ComponentRole`)
----------------------------------

Платформа может уточнять, какой именно слот данных запрашивается: например, Redis различает кодек
значения, ключа хэша и значения хэша. Ядро при этом не знает о слотах платформы: роль — это
generic-параметр `R extends ComponentRole` (такой же, как `C extends TestSerdeContext`), а
платформенный enum подставляется в `TestSerdeAdapter`/`TestSerdeConverterFactory`/
`TestSerdeProviderFactory`, поэтому `adapt`/`create` получают типизированную роль.

* `getRole()` — точная роль компонента; по умолчанию `null`;
* `getRoleClass()` — класс роли, если роль несёт данные и не сводится к одной константе; по
  умолчанию `null`. Например, PostgreSQL передаёт в роли `PostgresTypeDescriptor`, а фабрика
  объявляет `getRoleClass() = PostgresTypeDescriptor.class`;
* в `matches(..., role)` приоритет у `getRole()`: заданная роль подходит только при совпадающем
  `name()`. Если `getRole()` равен `null`, а `getRoleClass()` задан, подходит любой не-`null`
  экземпляр этого класса. Если оба равны `null`, компонент универсален;
* специфичность: точная роль > класс роли > универсальная компонента;
* роль (её фактический экземпляр) входит в ключ разрешения у провайдеров, фабрик и адаптеров,
  поэтому разные слоты и разные описания типов одного источника не смешиваются;
* у `SerdeManager` три входа, и роль передаётся в них явно: `resolve(props, ..., role)` разрешает
  конвертер из конфигурации, `resolveCodec(props, ..., role)` собирает двунаправленный кодек из двух
  разрешений, а `adapt(source, props, ..., role)` адаптирует уже готовый источник; передайте `null`,
  если роль не нужна.

Свой декоратор конвертера (`TestSerdeDecoratorFactory`)
-------------------------------------------------------

Декоратор оборачивает уже разрешённый конвертер — так ядро накладывает бинарный конверт
(`BinaryEnvelopeSerializerDecorator`/`BinaryEnvelopeDeserializerDecorator`). Декоратор выбирается по
классу конфига, контексту и направлению, и в отличие от конвертеров он инвариантен: объявленная
пара `getInputClass()`/`getOutputClass()` должна быть равна запрошенной (`equals`, `null` — «любой
тип»), иначе декоратор к этому разрешению не применяется. Благодаря этому сериализующий декоратор
получает только запросы `Object → ByteBuffer`, а десериализующий — только `ByteBuffer → Object`.
Верните `null` или исходный конвертер, если декоратор не применим по своей конфигурации; все
подходящие декораторы применяются по порядку бинов.

```java
@Component
@Getter
public class MyDecoratorFactory implements TestSerdeDecoratorFactory<
        Object, Object, TestSerdeContext, StandardSerdeProperties> {

    @Nullable
    private final Class<Object> inputClass = null;
    @Nullable
    private final Class<Object> outputClass = null;
    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    @Override
    public TestSerdeConverter<Object, Object, TestSerdeContext> decorate(
            TestSerdeConverter<Object, Object, TestSerdeContext> converter, StandardSerdeProperties config) {
        return new MyDecoratedConverter(converter);
    }
}
```

Свои теги бинарной упаковки (`BinarySegmentProvider`, `BinarySegment`)
---------------------------------------------------------------------

Если вам нужно упаковывать данные в кастомные бинарные заголовки (например, добавлять уникальные
хеш-суммы, подписи или динамические токены авторизации), вы можете добавить собственный тег
в синтаксис парсера `BinaryEnvelopeParser`.

Для этого реализуйте интерфейс сегмента `BinarySegment` и его фабрику `BinarySegmentProvider`.
Контракт сегмента:

* `read(buffer, ctx)` читает свой участок из `buffer` и сдвигает его позицию; через `ctx` сегменты
  обмениваются длиной нагрузки и размером подвала (`{CONTENT}` берёт из них нагрузку);
* `write(buffer, payload)` пишет участок в `buffer`; `payload` приходит копией-представлением, так
  что сегмент может читать его, не влияя на другие;
* `length()` — фиксированный размер сегмента на запись (`0` для переменных, например `{CONTENT}`).

### Пример создания тега XOR-маскирования `{XORMASK(mask)}`

**1. Создаём сам сегмент (логику записи и чтения байт):**

```java
package com.example.serde.segment;

import io.github.dimkich.integration.testing.serde.binary.BinarySegment;
import io.github.dimkich.integration.testing.serde.binary.ReadContext;

import java.nio.ByteBuffer;

public class XorMaskSegment implements BinarySegment {
    private final byte mask;

    public XorMaskSegment(byte mask) {
        this.mask = mask;
    }

    @Override
    public void read(ByteBuffer buffer, ReadContext ctx) {
        byte originalValue = (byte) (buffer.get() ^ mask);
        if (originalValue != 0x5A) {
            throw new RuntimeException("XOR mask mismatch");
        }
    }

    @Override
    public void write(ByteBuffer buffer, ByteBuffer payload) {
        byte originalValue = 0x5A;
        buffer.put((byte) (originalValue ^ mask));
    }

    @Override
    public int length() {
        return 1;
    }
}
```

**2. Регистрируем провайдер сегмента как `@Component`:**

```java
package com.example.serde.segment;

import io.github.dimkich.integration.testing.serde.binary.BinarySegment;
import io.github.dimkich.integration.testing.serde.binary.BinarySegmentProvider;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.List;

@Component // Провайдер автоматически встраивается в парсер BinaryEnvelopeParser
@Getter
public class XorMaskSegmentProvider implements BinarySegmentProvider {

    private final String name = "XORMASK"; // Имя тега для использования в YAML (регистр не важен)

    @Override
    public BinarySegment create(List<String> params) {
        byte mask = (byte) Integer.decode(params.iterator().next()).intValue();
        return new XorMaskSegment(mask);
    }
}
```

После этого вы можете использовать тег `{XORMASK(mask)}`, например `{XORMASK(0xAA)}`, в настройках
бинарных форматов:

```yaml
value:
  bean-ref: "testValueSerializer"
  binary-envelope: "{XORMASK(0xAA)}{LEN(SHORT, BE)}{CONTENT}"
```

---
[← На главную](../README.md)
