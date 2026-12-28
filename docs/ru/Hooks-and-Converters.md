# Хуки и преобразователи (BeforeTest, AfterTest, TestConverter)

[English version](../en/Hooks-and-Converters.md)

> **Разграничение:** здесь описаны lifecycle-хуки теста (`BeforeTest`, `AfterTest`, `TestConverter`). Хуки на методы
> приложения на уровне байт-кода (`@OnMethodEnter`, `@OnMethodExit`) описаны в [Хуки на методы](Method-Hooks.md),
> декларативные XML-хуки `<before>` и `<after>` — в разделе [Инициализация](Initialization.md).

## Обзор

Фреймворк предоставляет три функциональных интерфейса для расширения поведения тестов:

| Интерфейс       | Когда вызывается                         | Назначение                                      | Container |
|-----------------|------------------------------------------|-------------------------------------------------|-----------|
| `BeforeTest`    | Перед выполнением теста                  | Инициализация, настройка состояния, логирование | Да        |
| `AfterTest`     | После выполнения теста                   | Очистка, освобождение ресурсов, пост-обработка  | Да        |
| `TestConverter` | После выполнения теста, перед сравнением | Преобразование данных теста для сравнения       | Нет       |

`BeforeTest`, `AfterTest` и `TestConverter` — Spring-бины. Они вызываются для каждого узла дерева (`Container`,
`TestCase`, `TestPart`), кроме отключённых (`disabled`).

`TestConverter` вызывается только для исполняемых листьев — `TestCase` без частей и каждого `TestPart`. `TestCase`
с частями считается контейнером, поэтому конвертер выполняется для каждого его `Part`.

Хуки не наследуются от родительских узлов (в отличие от `init`). Порядок выполнения задаёт `@Order` (`Ordered`), а без
него — порядок регистрации бинов в контексте.

Хуки не меняют ожидаемый результат: `assertion.setExpected()` вызывается до `BeforeTest`, а сравнение — до
`AfterTest`. Для нормализации данных используйте `TestConverter`.

## BeforeTest

Функциональный интерфейс для выполнения кода перед тестом:

```java
@FunctionalInterface
public interface BeforeTest {
    void before(Test test) throws Exception;
}
```

Пример:

```java
@Configuration
static class Config {

    @Bean
    BeforeTest logTestStart() {
        return test -> log.info("Before: {}", test.getFullName());
    }

    @Bean
    BeforeTest clearTables() {
        return test -> {
            jdbcTemplate.update("DELETE FROM users");
            jdbcTemplate.update("DELETE FROM orders");
        };
    }
}
```

Несколько `BeforeTest` выполняются последовательно; порядок задаёт `@Order`:

```java
@Configuration
static class OrderedConfig {

    @Bean
    @Order(1)
    BeforeTest first() {
        return test -> System.out.println("First: " + test.getFullName());
    }

    @Bean
    @Order(2)
    BeforeTest second() {
        return test -> System.out.println("Second: " + test.getFullName());
    }
}
```

## AfterTest

Функциональный интерфейс для выполнения кода после теста:

```java
@FunctionalInterface
public interface AfterTest {
    void after(Test test) throws Exception;
}
```

Пример:

```java
@Configuration
static class Config {

    @Bean
    AfterTest logTestEnd() {
        return test -> log.info("After: {}", test.getFullName());
    }

    @Bean
    AfterTest cleanupResources() {
        return test -> Files.deleteIfExists(Path.of("/tmp/test-" + test.getFullName()));
    }
}
```

## TestConverter

Функциональный интерфейс для преобразования данных теста перед сравнением:

```java
@FunctionalInterface
public interface TestConverter {
    void convert(Test test) throws Exception;
}
```

Пример:

```java
@Configuration
static class Config {

    @Bean
    TestConverter trimStrings() {
        return test -> {
            if (test.getResult() instanceof String) {
                test.setResult(((String) test.getResult()).trim());
            }
        };
    }

    @Bean
    TestConverter normalizeBigDecimal() {
        return test -> {
            if (test.getResult() instanceof BigDecimal) {
                test.setResult(((BigDecimal) test.getResult()).stripTrailingZeros());
            }
        };
    }

    @Bean
    TestConverter sortStrings() {
        return test -> {
            if (test.getResult() instanceof List<?> list) {
                test.setResult(list.stream()
                        .sorted(Comparator.comparing(Object::toString))
                        .toList());
            }
        };
    }
}
```

### Test.custom

Поле `Test.custom` предназначено для хранения дополнительных читаемых данных о тесте. В него пишут через
`test.addCustom(key, value)`; ключи хранятся в `TreeMap`, поэтому в XML они выводятся по алфавиту.

| Задача                                               | Как решить через `custom`                |
|------------------------------------------------------|------------------------------------------|
| Сложные объекты в `result` плохо читаются в XML      | Добавить краткое описание                |
| Нужны метаданные для отладки                         | Сохранить в `custom`                     |
| Нужна дополнительная информация для отчёта           | Добавить в `custom`                      |

```java
@Bean
TestConverter addReadableCustomData() {
    return test -> {
        if (test.getResult() instanceof ComplexObject obj) {
            test.addCustom("readableSummary", obj.toSummaryString());
            test.addCustom("itemCount", obj.getItems().size());
        }
    };
}
```

В XML это выглядит так (значение `Integer` помечается типом, строки — без типа):

```xml
<test type="Case" name="complexTest">
    <bean>service</bean>
    <method>run</method>
    <result type="ComplexObject">
        ...
    </result>
    <custom>
        <itemCount type="Integer">5</itemCount>
        <readableSummary>Order created with 5 items</readableSummary>
    </custom>
</test>
```

### Порядок выполнения конвертеров

Если зарегистрировано несколько `TestConverter`, они выполняются последовательно; порядок задаёт `@Order`:

```java
@Configuration
static class Config {

    @Bean
    @Order(1)
    TestConverter trim() {
        return test -> test.setResult(((String) test.getResult()).trim());
    }

    @Bean
    @Order(2)
    TestConverter lowerCase() {
        return test -> test.setResult(((String) test.getResult()).toLowerCase());
    }
}
```

Результат: `trim()` → `toLowerCase()`.

## Полная схема жизненного цикла теста

```
┌─────────────────────────────────────────────────────────────┐
│                    TestExecutor.before()                    │
│  ├── assertion.setExpected(test)                            │
│  ├── testMessages.reset(), waitCompletion.start()           │
│  ├── test.before()                                          │
│  │   ├── initializationService.beforeTest()                 │
│  │   └── BeforeTest.before() ← Container, Case, Part        │
│  ├── waitCompletion.waitCompletion()                        │
│  └── testDataStorages.prepareForTest()                      │
└─────────────────────────────────────────────────────────────┘
                            ↓
┌─────────────────────────────────────────────────────────────┐
│           TestExecutor.runTest() (исполняемые листья)       │
│  ├── waitCompletion.start()                                 │
│  ├── StubAnswer.enable()                                    │
│  │   ├── testMessages.send() или executeMethod()            │
│  │   └── waitCompletion.waitCompletion()                    │
│  ├── testMessages.pollMessages()                            │
│  ├── testDataStorages.getDiff()                             │
│  ├── TestConverter.convert() ← только листья                │
│  └── assertion.assertTestsEquals()                          │
└─────────────────────────────────────────────────────────────┘
                            ↓
┌─────────────────────────────────────────────────────────────┐
│                    TestExecutor.after()                     │
│  ├── test.after()                                           │
│  │   ├── initializationService.afterTest()                  │
│  │   ├── AfterTest.after() ← Container, Case, Part          │
│  │   └── assertion.afterTests() ← только для root           │
└─────────────────────────────────────────────────────────────┘
```

## Порядок выполнения хуков

Для дерева из примера:

```xml
<test type="Container">
    <test type="Container" name="#2">
        <test type="Case" name="#2#2">
            <test type="Part" name="#2#2#1">...</test>
            <test type="Part" name="#2#2#2">...</test>
        </test>
    </test>
</test>
```

хуки вызываются в таком порядке:

```
before root          ← Container (корень)
before #2            ← Container (вложенный)
before #2#2          ← TestCase
before #2#2#1        ← TestPart
#2#2#1               ← выполнение теста (только Case/Part)
after #2#2#1         ← TestPart
before #2#2#2        ← TestPart
#2#2#2               ← выполнение теста (только Case/Part)
after #2#2#2         ← TestPart
after #2#2           ← TestCase
after #2             ← Container (вложенный)
after root           ← Container (корень)
afterTests root      ← Assertion (только для root)
```

## Хуки и init

| Характеристика               | BeforeTest/AfterTest/TestConverter | init (TestInit)                      |
|------------------------------|------------------------------------|--------------------------------------|
| **Тип**                      | Spring-бины                        | XML-конфигурация                     |
| **Наследование**             | **Нет** (выполняются для всех)     | **Да** (наследуется сверху вниз)     |
| **Выполнение для Container** | Да                                 | Да                                   |
| **Выполнение для Case**      | Да                                 | Да                                   |
| **Выполнение для Part**      | Да                                 | Да                                   |
| **Сброс состояния**          | Нет (зависит от кода)              | Да (перед каждым Case)               |
| **Когда использовать**       | Логирование, очистка, нормализация | Инициализация данных, очистка таблиц |

## Практический пример

### Конфигурация с хуками и конвертерами

```java
package com.example.config;

import io.github.dimkich.integration.testing.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class TestHooksConfig {

    private final JdbcTemplate jdbcTemplate;

    public TestHooksConfig(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Bean
    BeforeTest logAllTests() {
        // Выполняется для Container, Case, Part
        return test -> System.out.println("Before: " + test.getFullName()
                + " (type=" + test.getScope() + ")");
    }

    @Bean
    BeforeTest clearTables() {
        return test -> {
            jdbcTemplate.update("DELETE FROM orders");
            jdbcTemplate.update("DELETE FROM users");
        };
    }

    @Bean
    AfterTest logAllTestsEnd() {
        return test -> System.out.println("After: " + test.getFullName());
    }

    @Bean
    TestConverter normalizeResult() {
        // Выполняется только для исполняемых листьев
        return test -> {
            if (test.getResult() instanceof String) {
                test.setResult(((String) test.getResult()).trim().replaceAll("\\s+", " "));
            }
            if (test.getResult() instanceof Order order) {
                test.addCustom("orderId", order.getId());
                test.addCustom("itemCount", order.getItems().size());
            }
        };
    }
}
```

### XML тест

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Case" name="createOrder">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-123</arg>
        <result type="Order">
            <id>ORDER-123</id>
            <status>CREATED</status>
        </result>
        <custom>
            <itemCount type="Integer">1</itemCount>
            <orderId>ORDER-123</orderId>
        </custom>
    </test>
</test>
```

### Класс теста

```java
package com.example;

import com.example.config.TestHooksConfig;
import io.github.dimkich.integration.testing.*;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.stream.Stream;

@IntegrationTesting
@SpringBootTest
@Import(TestHooksConfig.class)
public class OrderIntegrationTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    public OrderIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() throws Exception {
        return dynamicTestBuilder.build("tests/order.xml");
    }
}
```

## Частые проблемы

### Хуки выполняются для Container

**Причина:** ожидается, что хуки не выполняются для контейнеров.

**Решение:**

* Это нормальное поведение: `BeforeTest` и `AfterTest` выполняются для всех типов узлов, включая `Container`.
* Если хук не вызывается, проверьте регистрацию бина в Spring-контексте.

### TestConverter не вызывается для Container

**Причина:** ожидается, что конвертер выполняется для всех тестов.

**Решение:**

* `TestConverter` не вызывается для `Container` по дизайну.
* У контейнеров нет данных (`result`, `args`) для преобразования.
* Для логики на уровне контейнера используйте `BeforeTest`/`AfterTest`.

### Хуки выполняются в неправильном порядке

**Причина:** не задан порядок бинов.

**Решение:**

* Используйте `@Order` для явного указания порядка выполнения.
* Без `@Order` порядок определяется порядком регистрации бинов.

### TestConverter не применяется

**Причина:** конвертер зарегистрирован неправильно или выполняется для контейнера.

**Решение:**

* Убедитесь, что `TestConverter` — бин в Spring-контексте.
* Проверьте, что узел является исполняемым листьем (`TestCase` без частей или `TestPart`).

### Настройки не наследуются в хуках

**Причина:** хуки не участвуют в наследовании настроек.

**Решение:**

* Для наследуемых настроек используйте `init` в XML.
* Хуки выполняются одинаково для всех узлов дерева независимо от иерархии.

## Рекомендации

1. **BeforeTest** используйте для:
   * очистки состояния (БД, файлы, кэш) — выполняется для Container, Case, Part;
   * установки тестовых данных;
   * логирования начала теста (включая контейнеры).
2. **AfterTest** используйте для:
   * очистки ресурсов — выполняется для Container, Case, Part;
   * логирования результатов (включая контейнеры);
   * отправки метрик и уведомлений.
3. **TestConverter** используйте для:
   * нормализации данных перед сравнением — только для исполняемых листьев;
   * удаления нестабильных полей (timestamp, id);
   * маскирования чувствительных данных;
   * добавления читаемых данных в `Test.custom`.
4. **Избегайте** в хуках:
   * сложной бизнес-логики;
   * сетевых вызовов;
   * долгих операций.
5. **Помните:** `BeforeTest` и `AfterTest` выполняются для **всех** узлов (Container, Case, Part), `TestConverter` —
   только для `TestCase` без частей и `TestPart`. Хуки — Spring-бины, они **не наследуются**.
