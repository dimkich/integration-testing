Стабы в интеграционных тестах (StubBean, StubConstruction, StubStaticMethods)
================================================================================

[English version](../en/Stubs.md)

Обзор
-----

Фреймворк предоставляет три аннотации для настройки стабов на основе Mockito:

| Аннотация            | Назначение                          | Область применения                                     |
|----------------------|-------------------------------------|--------------------------------------------------------|
| `@StubBean`          | Создание стабов Spring-бинов        | Экземпляры бинов в контексте                           |
| `@StubConstruction`  | Создание стабов конструкторов       | Любые объекты, создаваемые через конструктор (не бины) |
| `@StubStaticMethods` | Создание стабов статических методов | Статические методы классов                             |

Все аннотации:

* Применяются на уровне тестового класса
* Поддерживают повторение (repeatable)
* Помечены мета-аннотацией `@IntegrationTesting`, поэтому отдельная `@IntegrationTesting` на классе не нужна
* Интегрируются с системой `StubCall` для конфигурации ожидаемых вызовов в XML

StubBean
------------

### Описание

Создаёт стаб или spy для **Spring-бина** по имени или типу.

```java
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Repeatable(StubBean.List.class)
public @interface StubBean {
    String name() default "";                    // Имя бина в Spring-контексте
    Class<?> stubClass() default Null.class;     // Тип бина (если name не указан)
    String stubClassName() default "";           // FQN типа (альтернатива stubClass)
    String[] methods() default {};               // Конкретные методы для подмены
    boolean spy() default false;                 // Использовать spy вместо стаба
    boolean cloneArgsAndResult() default false;  // Глубокое клонирование аргументов/результатов
}
```

### Когда использовать

**Используйте `@StubBean`, когда нужно подменить Spring-бин.**

### Примеры использования

**Стаб бина по имени:**

```java
@SpringBootTest
@StubBean(name = "paymentService")
public class OrderTest {
    // paymentService будет заменён на стаб
}
```

**Несколько стабов:**

```java
@SpringBootTest
@StubBean(name = "emailService")
@StubBean(name = "smsService", spy = true)
public class NotificationTest {
    // emailService --- стаб, smsService --- spy
}
```

**Spy для бина по типу:**

```java
@SpringBootTest
@StubBean(stubClass = UserService.class, spy = true)
public class UserTest {
    // Все бины типа UserService будут spy
}
```

### Когда использовать spy

`spy = true` используется, когда нужно **иногда выполнять реальный метод, а иногда нет**:

```java
@StubBean(name = "paymentService", spy = true)
```

**Типичные сценарии:**

* Выброс исключений в определённых условиях
* Частичное сохранение реальной логики
* Верификация вызовов с сохранением поведения

**Важно:** в стабах тоже можно задать конкретные методы через `methods = {...}`. `spy` не нужен, если нужно
ограничить набор подменяемых методов: для этого достаточно `methods`.

### Поведение

| Параметр                    | Значение по умолчанию              | Эффект                                                                                          |
|-----------------------------|------------------------------------|-------------------------------------------------------------------------------------------------|
| `spy = false`               | Полный стаб                        | Реальные методы не вызываются: возвращается `<result>` из `<stubCall>` или `null` по настройкам |
| `spy = true`                | Spy-режим                          | Реальные методы выполняются, если вызов не сопоставлен с `<stubCall>`                           |
| `cloneArgsAndResult = true` | Аргументы и результаты клонируются | Избегает побочных эффектов от общих ссылок                                                      |

StubConstruction
-------------------

### Описание

Перехватывает создание объектов указанного класса.

```java
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Repeatable(StubConstruction.List.class)
public @interface StubConstruction {
    String name() default "";                    // Имя стаба; по умолчанию --- простое имя класса
    Class<?> stubClass() default Null.class;     // Класс, чьи конструкторы перехватываются
    String stubClassName() default "";           // FQN класса (альтернатива stubClass)
    String[] methods() default {};               // Имена методов созданного объекта (опционально)
    boolean spy() default false;                 // Spy для созданных экземпляров
    boolean cloneArgsAndResult() default false;  // Клонирование аргументов/результатов
}
```

### Когда использовать

**Используйте `@StubConstruction`, когда нужно подменить объекты, которые не являются Spring-бинами.**

Подходит для любого объекта, который создаётся через конструктор:

* DTO и модели данных
* Клиенты внешних сервисов
* Утилитные классы
* Любые POJO, создаваемые через `new`

### Примеры использования

**Подмена создания объектов класса:**

```java
@SpringBootTest
@StubConstruction(stubClass = ExternalApiClient.class)
public class ApiTest {
    // new ExternalApiClient(...) вернёт стаб вместо реального объекта
}
```

**Spy для созданных экземпляров:**

```java
@SpringBootTest
@StubConstruction(stubClass = Order.class, spy = true)
public class OrderTest {
    // new Order(...) создаст реальный объект, но обернёт в spy
}
```

### Когда использовать stubClassName

`stubClassName` полезен, когда класс **недоступен напрямую**:

* Private классы
* Внутренние классы
* Классы без прямого доступа в classpath теста

```java
@StubConstruction(stubClassName = "com.example.internal.PrivateClass")
```

StubStaticMethods
--------------

### Описание

Перехватывает статические методы указанного класса.

```java
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Repeatable(StubStaticMethods.List.class)
public @interface StubStaticMethods {
    String name() default "";                    // Имя стаба; по умолчанию --- простое имя класса
    Class<?> stubClass() default Null.class;     // Класс для подмены статики
    String stubClassName() default "";           // FQN класса (альтернатива stubClass)
    String[] methods() default {};               // Конкретные статические методы
    boolean spy() default false;                 // Spy вместо полного стаба
    boolean cloneArgsAndResult() default false;  // Клонирование аргументов/результатов
}
```

### Когда использовать

**Используйте `@StubStaticMethods` для подмены статических методов utility-классов.**

**Типичные сценарии:**

* Utility-классы со статическими методами (IdGenerator, CryptoUtils, Validators)
* Статические фабрики
* Классы-помощники для работы с файлами, сетью, БД
* Генераторы случайных значений (кроме времени)

### Примеры использования

**Подмена статического метода utility-класса:**

```java
@SpringBootTest
@StubStaticMethods(stubClass = IdGenerator.class, methods = {"generate"})
public class OrderTest {
    // IdGenerator.generate() вернёт значение из <stubCall>
}
```

**Стаб для крипто-утилит:**

```java
@SpringBootTest
@StubStaticMethods(stubClassName = "com.example.utils.CryptoHelper")
public class CryptoTest {
    // Все статические методы CryptoHelper будут заменены стабами
}
```

**Несколько статических стабов:**

```java
@SpringBootTest
@StubStaticMethods(stubClass = IdGenerator.class, methods = {"generate"})
@StubStaticMethods(stubClass = Validators.class, methods = {"isValid"})
public class ValidationTest {
    // Оба статических класса будут заменены стабами
}
```

### Когда использовать stubClassName

`stubClassName` полезен, когда класс **недоступен напрямую**:

* Private классы
* Внутренние классы
* Классы без прямого доступа в classpath теста

```java
@StubStaticMethods(stubClassName = "com.example.internal.InternalUtils")
```

### Особенности

* Статические стабы активны только в пределах теста

⚠️ **Важно:** Для управления временем используйте `@MockJavaTime` и `<init type="DateTimeInit">`, а не `<stubCall>`
для `System.currentTimeMillis()`.

Интеграция с XML-тестами
------------------------

Стабы настраиваются через элемент `<stubCall>` в тестовом файле:

```xml
<test type="Case" name="со стабом">
    <bean>orderService</bean>
    <method>create</method>
    <arg>ORDER-123</arg>

    <!-- Ожидаемый вызов стаба -->
    <stubCall name="paymentService" method="charge">
        <arg>ORDER-123</arg>
        <arg type="BigDecimal">100.00</arg>
        <!-- Ожидаемый результат -->
        <result type="PaymentResult">
            <status>SUCCESS</status>
        </result>
    </stubCall>

    <result type="Order">
        <id>ORDER-123</id>
        <status>CREATED</status>
    </result>
</test>
```

### Наследование stubCall

Элементы `<stubCall>` **наследуются вверх по иерархии тестов**. Это позволяет вынести часто используемые стабы на
уровень контейнера или даже корня:

```xml
<test type="Container">
    <!-- Общие стабы для всех тестов в этом контейнере -->
    <stubCall name="IdGenerator" method="generate">
        <result>ID-001</result>
        <result>ID-002</result>
        <result>ID-003</result>
    </stubCall>

    <test type="Case" name="тест1">
        <bean>service1</bean>
        <method>run</method>
        <!-- IdGenerator.generate() будет возвращать значения из parent stubCall -->
    </test>

    <test type="Case" name="тест2">
        <bean>service2</bean>
        <method>run</method>
        <!-- IdGenerator.generate() будет возвращать значения из parent stubCall -->
    </test>
</test>
```

**Поиск stubCall** происходит от текущего теста вверх к корню --- используется первое совпадение
по `name`/`method`/`args`.

### Удаление неиспользованных stubCall

При обновлении тестового файла неиспользованные объявления `<stubCall>` удаляются из leaf-тестов: `Part` или `Case`
без вложенных частей. Контейнеры и `Case` с частями сохраняют свои `<stubCall>`, потому что их могут использовать
вложенные тесты.

Вызов считается использованным, если он был сопоставлен во время выполнения теста (включая вызовы с
`disabled="true"`) или был записан после реального вызова метода.

### Атрибуты stubCall

| Атрибут      | Описание                                                                                                          |
|--------------|-------------------------------------------------------------------------------------------------------------------|
| `name`       | Имя стаба: имя бина для `@StubBean`; `name()` или простое имя класса для `@StubConstruction`/`@StubStaticMethods` |
| `method`     | Имя метода для перехвата                                                                                          |
| `disabled`   | Не подставлять `<result>` и не менять аргументы: аргументы не проверяются, всегда вызывается реальный метод       |
| `anyArgs`    | Не проверять аргументы, но применять `<result>` как обычно                                                        |
| `repeatLast` | Повторять последний `<result>` и последний `<argChange>` в каждой очереди; без атрибута они чередуются по кругу   |

Если указаны и `disabled`, и `anyArgs`, побеждает `disabled`: вызов уходит в реальный метод без подстановки результата.

### Элементы внутри stubCall

| Элемент       | Описание                                                                                                     |
|---------------|--------------------------------------------------------------------------------------------------------------|
| `<arg>`       | Ожидаемый аргумент вызова; `any="true"` соответствует любому значению в этой позиции                         |
| `<argChange>` | Новое содержимое аргумента вызова; `index` --- номер аргумента с нуля, `type` --- тип значения               |
| `<result>`    | Ожидаемый результат: `Throwable` бросается, `CallRealMethod` вызывает реальный метод, остальные возвращаются |

Исключения с конструктором `(String)` или без аргументов восстанавливаются по `<message>`; если у исключения только конструктор `(Throwable)`, сообщение оборачивается в cause с тем же `toString()`, поэтому `<message>` остаётся стабильным.

### Последовательность результатов

Если указано несколько `<result>`, они возвращаются по очереди:

```xml
<stubCall name="counter" method="next">
    <result type="Integer">1</result>
    <result type="Integer">2</result>
    <result type="Integer">3</result>
</stubCall>
```

Первый вызов `counter.next()` вернёт `1`, второй --- `2`, третий --- `3`, затем цикл повторяется.

В начале каждого `Case` счётчик результатов сбрасывается, поэтому первый вызов в новом кейсе снова вернёт первый результат. Внутри одного кейса все `Part` продолжают общую последовательность; чтобы несколько шагов делили одну последовательность, оформляйте их как `Part` одного `Case`.

С атрибутом `repeatLast="true"` последний результат повторяется бесконечно:

```xml
<stubCall name="counter" method="next" repeatLast="true">
    <result type="Integer">1</result>
    <result type="Integer">2</result>
</stubCall>
```

Вызовы вернут `1`, `2`, `2`, `2`, ... .

### Изменение аргументов вызова (`argChange`)

Элемент `<argChange>` меняет **содержимое** уже переданного аргумента на месте, не заменяя ссылку.
Поддерживаются `byte[]`, `List`, `Set` и `Map`. Атрибут `index` задаёт номер аргумента с нуля,
атрибут `type` --- тип нового значения в обычном формате тестовых данных:

```xml
<stubCall name="cryptoService" method="digest">
    <arg type="byte[]">AQID</arg>
    <arg type="byte[]"/>
    <argChange index="1" type="byte[]">BAUG</argChange>
    <result type="Integer">3</result>
    <result type="Integer">2</result>
</stubCall>
```

Правила:

- Для `byte[]` копируется префикс значения; длина нового массива не может превышать длину
  переданного буфера, а хвост буфера сохраняется.
- Для `List`, `Set` и `Map` содержимое полностью заменяется. Пустой типизированный тег очищает
  коллекцию или мапу: `<argChange index="0" type="ArrayList"/>`.
- `List` заменяется только списком, `Set` --- множеством, `Map` --- мапой.
- Один `<argChange>` с данным `index` применяется на каждом вызове. Если для одного `index`
  указано несколько `<argChange>`, они образуют очередь: на каждом вызове берётся следующий элемент.
  Очереди для разных `index` независимы. Без `repeatLast` очереди чередуются по кругу, с
  `repeatLast="true"` повторяется последний элемент каждой очереди; счётчик вызовов общий с `<result>`.
- Сравнение `<arg>` выполняется по аргументам вызова **до** применения `<argChange>`. Если вызывающий
  код переиспользует уже изменённый объект, следующий вызов передаёт его новое содержимое.
- `disabled="true"` отключает и `<argChange>`: аргументы не меняются, вызывается реальный метод.
- Изменение выполняется до возврата, выброса исключения или вызова реального метода, поэтому
  `CallRealMethod` видит уже изменённый аргумент.
- Неизменяемые коллекции и мапы (`List.of`, `Set.of`, `Map.of`, `Collections.unmodifiable*`) изменить
  нельзя --- будет `IllegalStateException`. Неверный `index`, `null`-значение или несовпадение типов
  дают `IllegalArgumentException` с контекстом стаба.

Если в `Map` в XML есть ключ `index`, он конфликтует с атрибутом `<argChange index="...">` и не
поддерживается.

### Вызов реального метода (`CallRealMethod`)

Чтобы вместо возврата значения или исключения вызвать реальный метод, укажите результат:

```xml
<stubCall name="emailSender" method="send" anyArgs="true" repeatLast="true">
    <result type="IllegalStateException">
        <message>simulated broker outage</message>
    </result>
    <result type="CallRealMethod"/>
</stubCall>
```

Первый вызов завершится настроенным исключением, а все последующие пойдут в реальный метод.
`CallRealMethod` работает и для `spy = true`, и для обычного стаба.

- Возвращённое реальным методом значение возвращается вызывающему коду.
- Исключение реального метода пробрасывается без изменений.
- Результат реального вызова не записывается в `<result>` и не меняет сохранённый эталон.

### Wildcard-аргументы (`anyArgs`)

С `anyArgs="true"` стаб сопоставляется только по `name` и `method`, а аргументы вызова не проверяются:

```xml
<stubCall name="emailSender" method="send" anyArgs="true">
    <result>sent</result>
</stubCall>
```

Подходит для аргументов, которые неудобно описывать в XML, например для Avro-сообщений.

Для wildcard только в одной позиции используйте `<arg any="true"/>`; остальные аргументы при этом сравниваются как обычно:

```xml
<stubCall name="sender" method="send">
    <arg>ORDER-123</arg>
    <arg any="true"/>
    <result>sent</result>
</stubCall>
```

Не путайте с `disabled="true"`: `anyArgs` отключает только сравнение аргументов и применяет `<result>`,
а `disabled` отключает сам стаб и вызывает реальный метод. Поиск по-прежнему идёт от текущего теста вверх,
и используется первое совпадение `name`/`method`/`args`; более узкие `<stubCall>` объявляйте раньше wildcard
в том же тесте или в более глубоком.

### Кастомное сравнение аргументов

Для сложных типов зарегистрируйте кастомное сравнение в `TestSetupModule`:

```java
@Configuration
public class TestConfig {
    @Bean
    TestSetupModule testSetupModule() {
        return new TestSetupModule()
            .addEqualsForType(MyComplexType.class, (a, b) -> a.getId().equals(b.getId()));
    }
}
```

Как работают стабы
------------------

### Порядок обработки вызова

```
Вызов метода стаба
    ↓
Найден stubCall с disabled="true"? → выполняется реальный метод, аргументы не проверяются
    ↓
Поиск stubCall по name/method/args (args пропускаются при anyArgs; включая родительские тесты)
    ├── Найден → применить текущий <argChange> (по кругу или с repeatLast):
    │            взять текущий <result> (по кругу или с repeatLast):
    │            Throwable → выбросить;
    │            CallRealMethod → выполнить реальный метод;
    │            иначе → вернуть значение
    └── Не найден → в зависимости от настроек integration.testing.stub.*:
                    выполнить реальный метод / вернуть deep mock / вернуть null;
                    фактический вызов добавляется в тест (кроме spy без spyCreateData)
```

Частые проблемы
---------------

### Стаб не применяется

**Причина:** `name` в `<stubCall>` не совпадает с именем стаба (имя бина для `@StubBean`; `name()` или простое имя
класса для `@StubConstruction`/`@StubStaticMethods`).
**Решение:**

```java
// ✅ Правильно: имя совпадает с @Bean или @Component
@StubBean(name = "myService")

// ❌ Ошибка: имя не совпадает
@StubBean(name = "wrongName")
```

### Конфликт имён стабов

**Причина:** Несколько стабов с одинаковым именем.
**Решение:**

```java
// ✅ Использовать уникальные имена
@StubConstruction(name = "apiClientV1", stubClass = ExternalApiClient.class)
@StubConstruction(name = "apiClientV2", stubClass = LegacyApiClient.class)
```

### Аргументы не совпадают при сравнении

**Причина:** Сравнение аргументов в `StubCall` рекурсивное (AssertJ).
**Решение:**

* Убедитесь, что типы аргументов совпадают
* Для сложных объектов зарегистрируйте кастомное сравнение в `TestSetupModule` --- см. раздел
  «Кастомное сравнение аргументов»

### Статический стаб не работает

**Причина:** метод не перечислен в `methods` (сравнение по имени, без параметров) или класс не найден по
`stubClassName`.
**Решение:**

* Перечислите нужные имена методов в `methods` или не указывайте `methods` --- тогда стабятся все
* Проверьте полное имя класса: для вложенного класса --- с `$` (`com.example.Outer$Inner`)

Рекомендации
------------

1. **Используйте `name` для явной идентификации** --- особенно когда подменяется несколько бинов одного типа.
2. **Используйте spy для выборочного выполнения реальных методов** --- например, для выброса исключений в определённых
   условиях.
3. **Включайте `cloneArgsAndResult` для изменяемых объектов** --- предотвращает неожиданные изменения данных между
   тестом и стабом.
4. **Выносите общие стабы на уровень контейнера** --- часто используемые стабы (IdGenerator, случайные значения) можно
   определить в родительском `Container` для переиспользования.
5. **Не используйте `<stubCall>` для времени** --- для управления временем используйте `@MockJavaTime` и `DateTimeInit`.
6. **Проверяйте уникальность `name`** --- дублирование имён приводит к `IllegalArgumentException`.
7. **Используйте `disabled="true"` в `<stubCall>`** для временного отключения проверки вызова без удаления из XML.
8. **Регистрируйте кастомное сравнение в `TestSetupModule`** --- используйте `addEqualsForType()` для сложных типов
   аргументов.
9. **Используйте `stubClassName` для недоступных классов** --- private, внутренние классы, классы без прямого доступа.
