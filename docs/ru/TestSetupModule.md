TestSetupModule
===============

Обзор
-----

`TestSetupModule` --- это центральный модуль конфигурации фреймворка для регистрации типов, алиасов, кастомных
сериализаторов и других настроек сериализации/десериализации тестов.

Назначение
----------

Модуль решает следующие задачи:

| Задача                            | Описание                                                                           |
|-----------------------------------|------------------------------------------------------------------------------------|
| **Регистрация полиморфных типов** | Связывает Java-классы с логическими именами в тестовых данных                      |
| **Настройка алиасов**             | Задаёт дополнительное имя для чтения и записи типа в тесте                         |
| **Кастомизация Jackson**          | Добавление модулей, фильтров, миксинов для сериализации                            |
| **Настройка клонирования**        | Конфигурация поведения клонирования для специфических типов                        |
| **Кастомное сравнение**           | Регистрация собственных предикатов равенства для типов                             |

Создание модуля
---------------

```java
@Bean  
TestSetupModule testSetupModule() {  
    return new TestSetupModule()  
        .addSubTypes(MyDto.class, "MyDto")  
        .addAlias(ByteArrayResource.class, "Resource")  
        .addJacksonModule(new MyCustomModule());  
}  

```

Можно объявить несколько бинов `TestSetupModule` --- их настройки объединяются.

Методы конфигурации
-------------------

### Регистрация типов

| Метод                                                                                 | Описание                                                                     | Пример                                                           |
|---------------------------------------------------------------------------------------|------------------------------------------------------------------------------|------------------------------------------------------------------|
| `addParentType(Class<?> type)`                                                        | Объявляет базовый тип: для него в `type` доступны зарегистрированные подтипы | `.addParentType(AbstractMessage.class)`                          |
| `addBaseType(Class<?> baseType)`                                                      | Вся иерархия пишется под именем базового типа (simple name)                  | `.addBaseType(ParameterizedTypeReference.class)`                 |
| `addBaseType(Class<?> baseType, String name)`                                         | То же с явным именем                                                         | `.addBaseType(MyValue.class, "Value")`                           |
| `addSubTypes(Class<?> subType, String name)`                                          | Регистрирует подтип с явным именем                                           | `.addSubTypes(MyDto.class, "MyDto")`                             |
| `addSubTypes(Class<?>... classes)`                                                    | Регистрирует подтипы с именами по умолчанию (simple name)                    | `.addSubTypes(MyDto1.class, MyDto2.class)`                       |
| `addSubTypes(String packageName)`                                                     | Сканирует пакет и регистрирует все классы как подтипы                        | `.addSubTypes("com.example.dto")`                                |
| `addSubTypes(String packageName, Set<Class<?>> exclude)`                              | Сканирует пакет с исключениями                                               | `.addSubTypes("com.example.dto", Set.of(Excluded.class))`        |
| `addSubTypes(String packageName, Set<Class<?>> exclude, boolean includeInnerClasses)` | То же с включением внутренних классов                                        | `.addSubTypes("com.example.dto", Set.of(), true)`                |
| `addSubTypes(JsonSubTypes jsonSubTypes)`                                              | Регистрирует подтипы из аннотации `@JsonSubTypes`                            | `.addSubTypes(Selector.class.getAnnotation(JsonSubTypes.class))` |

Сканирование пакета обходит подпакеты и регистрирует конкретные классы: интерфейсы, абстрактные классы (кроме
содержащих метод с `@Lookup`) и внутренние классы (если не включены явно) пропускаются. `addParentType` нужен,
чтобы для базового типа работал атрибут `type` у его подтипов; сами подтипы регистрируйте через `addSubTypes`.
`addBaseType` задаёт общее имя целой иерархии: например, любые реализации `ParameterizedTypeReference` пишутся
в тесте как `ParameterizedTypeReference`.

### Алиасы типов

| Метод                                      | Описание                              | Пример                                           |
|--------------------------------------------|---------------------------------------|--------------------------------------------------|
| `addAlias(Class<?> subType, String alias)` | Добавляет альтернативное имя для типа | `.addAlias(ByteArrayResource.class, "Resource")` |

Алиас --- дополнительное имя для записи и чтения типа в тесте: так реализация (`ImmutableCollections$List12`)
или нетипичный класс (`ByteArrayResource`) пишется привычным именем (`ArrayList`, `Resource`).

### Jackson модули и фильтры

| Метод                                                             | Описание                                 | Пример                                    |
|-------------------------------------------------------------------|------------------------------------------|-------------------------------------------|
| `addJacksonModule(com.fasterxml.jackson.databind.Module module)`  | Добавляет Jackson-модуль                 | `.addJacksonModule(new JavaTimeModule())` |
| `addJacksonFilter(String id, PropertyFilter filter)`              | Добавляет Jackson-фильтр                 | `.addJacksonFilter("filterId", myFilter)` |

### Нормализация сообщений исключений

| Метод                                                                  | Описание                                              | Пример                                                                  |
|------------------------------------------------------------------------|-------------------------------------------------------|-------------------------------------------------------------------------|
| `addExceptionMessageNormalizer(ExceptionMessageNormalizer normalizer)` | Добавляет правило преобразования сообщения исключения | `.addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())` |

Нормализаторы применяются только при сериализации `Throwable` и `ExceptionDto`: сообщение в эталонных данных
становится стабильным между версиями библиотек, а объект в рантайме не меняется. Правила выполняются в порядке
регистрации, каждое получает результат предыдущего. Готовые правила --- в `ExceptionMessageNormalizers`:
`jackson()`, `springHttp()`, `redissonChannel()`, `zookeeper()`. По умолчанию правил нет.

### Настройка клонирования

| Метод                                                               | Описание                          | Пример                                                                      |
|---------------------------------------------------------------------|-----------------------------------|-----------------------------------------------------------------------------|
| `clonerFieldAction(Class<?> type, String field, CopyAction action)` | Действие для конкретного поля     | `.clonerFieldAction(Throwable.class, "stackTrace", CopyAction.ORIGINAL)`    |
| `clonerFieldAction(Field field, CopyAction action)`                 | Действие для поля через рефлексию | `.clonerFieldAction(field, CopyAction.ORIGINAL)`                            |
| `clonerTypeAction(Class<?> type, CopyAction action)`                | Действие для всех полей типа      | `.clonerTypeAction(SecureRandom.class, CopyAction.ORIGINAL)`                |
| `clonerTypeAction(Predicate<Class<?>> type, CopyAction action)`     | Действие для типов по предикату   | `.clonerTypeAction(Throwable.class::isAssignableFrom, CopyAction.ORIGINAL)` |

### Кастомное сравнение

| Метод                                                                       | Описание                                 | Пример                                                      |
|-----------------------------------------------------------------------------|------------------------------------------|-------------------------------------------------------------|
| `addEqualsForType(Class<T> type, BiPredicate<? super T, ? super T> equals)` | Регистрирует предикат равенства для типа | `.addEqualsForType(SecureRandom.class, (sr1, sr2) -> true)` |

Предикат ищется по точному типу, затем по суперклассу и интерфейсу. Пользовательский предикат перекрывает
встроенный пресет фреймворка и убирает изменение этого типа из `<diff>`.

### Представление в `<diff>`

Методы ниже задают, как ваши типы выглядят в `<diff>`:

| Метод                                                                     | Что задаёт                                                                     |
|---------------------------------------------------------------------------|--------------------------------------------------------------------------------|
| `addDiffKeyPresenter(Class<T> type, DiffPresenter<? super T> presenter)`  | представление ключа записи: скалярное тело — строкой, структурное — объектом   |
| `addDiffPresenter(Class<T> type, DiffPresenter<? super T> presenter)`     | представление значения: тело, тип и атрибуты (сам diff считает фреймворк)      |
| `addDiffRenderer(Class<T> type, DiffRenderer<? extends T> renderer)`      | рендерер тела: как считается и записывается разница тела                       |
| `addEqualsForType(Class<T> type, BiPredicate<? super T, ? super T>)`      | предикат равенства: изменение такого типа не попадает в diff                   |

Выбирается самый конкретный зарегистрированный тип: регистрация для подтипа перекрывает регистрацию для
родителя независимо от порядка добавления. Пользовательская регистрация того же типа перекрывает встроенную.
Презентеры ключей и значений ищутся раздельно.

Контракты, примеры и правила — в разделе [Расширение diff](Storage-Diff-Extensibility.md). Как
читать и писать `<diff>`, описано в разделе [Изменения хранилищ](Storage-Diff.md).

Пример конфигурации
-------------------

```java
@Configuration  
public class AdvancedTestConfig {  
    
    @Bean  
    TestSetupModule testSetupModule() {  
        return new TestSetupModule()  
            // Дерево типов AbstractMessage: у подтипов доступен type в XML  
            .addParentType(AbstractMessage.class)  
            
            // Сканирование пакета и регистрация из аннотации  
            .addSubTypes("com.example.dto", Set.of(DtoExcluded.class))  
            .addSubTypes(Selector.class.getAnnotation(JsonSubTypes.class))  
            
            // Алиасы  
            .addAlias(ByteArrayResource.class, "Resource")  
            
            // Jackson модули и миксины  
            .addJacksonModule(new JavaTimeModule())  
            .addJacksonModule(new SimpleModule()  
                .setMixInAnnotation(Throwable.class, ThrowableMixIn.class)  
                .setMixInAnnotation(SecureRandom.class, SecureRandomMixIn.class))  
            
            // Стабилизация сообщений исключений  
            .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())  
            
            // Настройка клонирования  
            .clonerTypeAction(Throwable.class::isAssignableFrom, CopyAction.ORIGINAL)  
            .clonerTypeAction(SecureRandom.class, CopyAction.ORIGINAL)  
            
            // Кастомное сравнение  
            .addEqualsForType(SecureRandom.class, (sr1, sr2) -> true);  
    }  
}  

```

Предварительно зарегистрированные типы
--------------------------------------

Фреймворк уже регистрирует следующие распространённые типы:

### Типы тестов

| Класс           | Имя         |
|-----------------|-------------|
| `TestContainer` | `Container` |
| `TestCase`      | `Case`      |
| `TestPart`      | `Part`      |

### Примитивы и обёртки

| Класс                                                                                   | Имя         |
|-----------------------------------------------------------------------------------------|-------------|
| `String`, `Character`, `Long`, `Integer`, `Short`, `Byte`, `Double`, `Float`, `Boolean` | Простое имя |
| `BigDecimal`, `BigInteger`                                                              | Простое имя |
| `boolean`, `char`, `byte`, `short`, `int`, `long`, `double`, `float`                    | Простое имя |

### Коллекции и массивы

| Класс                                                                                             | Имя                |
|---------------------------------------------------------------------------------------------------|--------------------|
| `ArrayList`, `LinkedHashMap`, `TreeMap`, `LinkedHashSet`, `TreeSet`                               | Простое имя        |
| `byte[]`, `short[]`, `int[]`, `long[]`, `double[]`, `boolean[]`, `char[]`, `Object[]`, `String[]` | Простое имя с `[]` |

Неизменяемые списки и мапы JDK (`List.of(...)`, `Collections.singletonList(...)`) пишутся алиасом `ArrayList`,
неизменяемая мапа --- `LinkedHashMap`, а `ZoneOffset` --- `ZoneId`.

### Дата и время

| Класс                                                    | Имя         |
|----------------------------------------------------------|-------------|
| `LocalTime`, `OffsetTime`, `LocalDate`, `LocalDateTime`  | Простое имя |
| `ZonedDateTime`, `Instant`, `Date`, `ZoneId`, `Duration` | Простое имя |

### Специальные типы

| Класс                                                                                                                                                                                        | Имя/Алиас          |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------|
| `SecureRandom`, `CallRealMethod`, `InetAddress`                                                                                                                                              | Простое имя        |
| `ByteArrayResource`                                                                                                                                                                          | `Resource` (алиас) |
| `ByteArrayInputStream`                                                                                                                                                                       | Простое имя        |
| `UUID`, `Class`, `DiffResult`                                                                                                                                                                | Простое имя        |
| `Throwable`, `RuntimeException`, `IllegalStateException`, `NullPointerException`, `IllegalArgumentException`, `NumberFormatException`, `ClassCastException`, `UnsupportedOperationException` | Простое имя        |

Полиморфные базовые типы (`Object`, `Throwable`, `Test`, `Type`, `AbstractMessage`, `TestInit`) и базовые типы
(`Type`, `ParameterizedTypeReference`, `InetAddress`) фреймворк регистрирует сам. Прочие подтипы исключений
(`IOException`, `AssertionError` и т.п.) нужно регистрировать через `addSubTypes`.

💡 **Совет:** Не нужно регистрировать эти типы повторно --- они уже доступны для использования в тестах.

Как это работает
----------------

Тип, который встречается в атрибуте `type`, должен быть зарегистрирован. В тестовом файле используется
**логическое имя** из регистрации; полное имя класса в атрибуте `type` не поддерживается. (В строковых
описаниях типов --- атрибут `type="Type"`, `ParameterizedTypeReference`, `targetClass` в serde --- полное имя
класса допустимо.) Если тип не зарегистрирован, десериализация завершится ошибкой. Одинаковое имя для двух
типов --- ошибка при старте: `SubType with name <имя> already added`; повторная регистрация базового типа ---
`Base type with <класс> already added`.

CopyAction для клонирования
---------------------------

| Значение              | Описание                                                  |
|-----------------------|-----------------------------------------------------------|
| `CopyAction.DEFAULT`  | По умолчанию: копировать объект, если тип не неизменяемый |
| `CopyAction.ORIGINAL` | Использовать оригинальный объект (не копировать)          |
| `CopyAction.NULL`     | Записать `null` вместо объекта (не для примитивных полей) |
| `CopyAction.SKIP`     | Пропустить поле (применимо только к полям)                |

Частые проблемы
---------------

### Конфликт имён типов

**Причина:** Два типа зарегистрированы с одинаковым логическим именем.  
**Решение:** Уникальные имена:

```java
// ❌ Ошибка: SubType with name Dto already added  
.addSubTypes(FirstDto.class, "Dto")  
.addSubTypes(SecondDto.class, "Dto")  

// ✅ Правильно  
.addSubTypes(FirstDto.class, "FirstDto")  
.addSubTypes(SecondDto.class, "SecondDto")  

```

### Тип не найден при десериализации

**Причина:** Тип не зарегистрирован в `TestSetupModule`, а в атрибуте `type` указано короткое имя.  
**Решение:** Зарегистрируйте тип:

```java
.addSubTypes(MyMissingType.class, "MyMissingType")  
```

⚠️ **Важно:** В атрибуте `type` фреймворк использует только логические имена из регистрации; полное
квалифицированное имя в `type` не поддерживается.

### Тип неожиданно клонируется или, наоборот, не копируется

**Причина:** Для типа или его поля действует не то действие клонирования.  
**Решение:**

```java
// Не копировать объект (использовать оригинал)  
.clonerTypeAction(MyType.class, CopyAction.ORIGINAL)  

// Не копировать всю иерархию  
.clonerTypeAction(MyBaseType.class::isAssignableFrom, CopyAction.ORIGINAL)  

// Пропустить конкретное поле или использовать null  
.clonerFieldAction(MyType.class, "cache", CopyAction.SKIP)  

```

Рекомендации
------------

1. **Регистрируйте полиморфные базовые типы и подтипы** --- если тип встречается в атрибуте `type` (в `<arg>`,
   `<result>`, `<diff>` и т.д.), базовый тип объявите через `addParentType`, а подтипы --- через `addSubTypes`.
2. **Проверяйте уникальность имён** --- фреймворк выбросит исключение при дублировании имени типа.
3. **Используйте сканирование пакетов для DTO** --- вместо ручной регистрации каждого типа:

   ```java
   .addSubTypes("com.example.dto")  

   ```

4. **Настраивайте клонирование для изменяемых типов, которые не нужно копировать** --- встроенные `Throwable`,
   `Resource`, `Type` уже настроены; для своих shared-объектов задайте `CopyAction.ORIGINAL`.
