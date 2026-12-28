Иерархия тестов
===============

Структура тестов
----------------

Фреймворк использует трёхуровневую иерархию тестов для организации тестовых сценариев:

```
test type="Container" (корень, обязателен, name не требуется)  
├── test type="Container" (вложенный контейнер, name обязателен)  
│   ├── test type="Container" (можно вкладывать глубже, name обязателен)  
│   └── test type="Case" (тест-кейс, name обязателен)  
│       └── test type="Part" (часть кейса, name обязателен)  
└── test type="Case" (тест-кейс, name обязателен)  
    └── test type="Part" (часть кейса, name обязателен)  

```

Типы тестов
-----------

| Тип         | Описание                       | Может быть родителем | Может быть ребёнком           | Запускает тест                            | `name`                                             |
|-------------|--------------------------------|----------------------|-------------------------------|-------------------------------------------|----------------------------------------------------|
| `Container` | Группирует тесты логически     | `Container`, `Case`  | Только корень или `Container` | **Нет** (только группирует)               | Необязательно для корня, обязательно для вложенных |
| `Case`      | Отдельный тест или шаги `Part` | `Part`               | Только `Container`            | **Да**, либо вместо этого содержит `Part` | **Обязательно**                                    |
| `Part`      | Шаг многошагового теста        | Нет                  | Только `Case`                 | **Да** (обязан)                           | **Обязательно**                                    |

Правила иерархии
----------------

### Обязательные правила

1. **Корень всегда `Container`**

   ```
   xml  
   <!-- ✅ Правильно: корень без name -->  
   <test type="Container">  
       <test type="Case" name="test1">...</test>  
   </test>  

   <!-- ❌ Ошибка: корень должен быть Container -->  
   <test type="Case" name="root">  
       <bean>service</bean>  
   </test>  

   ```

2. **`name` обязателен для всех кроме корня**

   ```
   xml  
   <!-- ✅ Правильно -->  
   <test type="Container">  
       <test type="Case" name="сценарий1">...</test>  
       <test type="Container" name="группа">  
           <test type="Case" name="сценарий2">...</test>  
       </test>  
   </test>  

   <!-- ❌ Ошибка: Case без name -->  
   <test type="Container">  
       <test type="Case">...</test>  
   </test>  

   ```

3. **`Case` только внутри `Container`**

   ```
   xml  
   <!-- ✅ Правильно -->  
   <test type="Container">  
       <test type="Case" name="test1">...</test>  
   </test>  

   <!-- ❌ Ошибка: Case не может быть ребёнком Case -->  
   <test type="Case" name="parent">  
       <test type="Case" name="child">...</test>  
   </test>  

   ```

4. **`Part` только внутри `Case`**

   ```
   xml  
   <!-- ✅ Правильно -->  
   <test type="Case" name="multiStep">  
       <test type="Part" name="step1">...</test>  
       <test type="Part" name="step2">...</test>  
   </test>  

   <!-- ❌ Ошибка: Part не может быть ребёнком Container -->  
   <test type="Container" name="root">  
       <test type="Part" name="step1">...</test>  
   </test>  

   ```

Способы запуска теста
---------------------

Тест выполняет действие одним из двух способов:

1. **Вызов метода Spring-бина** --- `<bean>` и `<method>` (с аргументами `<arg>` и ожидаемым результатом `<result>`).
2. **Отправка входящего сообщения** --- `<inboundMessage type="...">`.

```
xml  
<!-- 1. Вызов метода бина -->  
<test type="Case" name="вызовМетода">  
    <bean>greetingService</bean>  
    <method>greet</method>  
    <arg>Мир</arg>  
    <result>Привет, Мир!</result>  
</test>  

<!-- 2. Отправка входящего сообщения -->  
<test type="Case" name="входящееСообщение">  
    <inboundMessage type="KafkaRecord" connection="kafka1" topic="order-in">  
        <key>order-1</key>  
        <value>{"orderId": 1}</value>  
    </inboundMessage>  
    <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">  
        <key>order-1</key>  
        <value>{"orderId": 1, "status": "PROCESSED"}</value>  
    </outboundMessage>  
</test>  

```

⚠️ **Важно:** `bean`/`method` и `inboundMessage` --- **взаимоисключающие** способы запуска. Если
указан `inboundMessage`, фреймворк только отправляет сообщение, а `bean`/`method` не вызывает. Результат
отправки проверяется через `<outboundMessage>` и `<diff>`; тип сообщения и его атрибуты описаны в
документации соответствующего модуля (Kafka, Redis, Web).

Правила выполнения по типам
---------------------------

| Тип         | Что делает                                                                                                               |
|-------------|--------------------------------------------------------------------------------------------------------------------------|
| `Container` | Ничего не выполняет, только группирует дочерние тесты и наследство `init`                                                |
| `Case`      | Выполняет тест или, если содержит `Part`, только группирует шаги (свой `bean`/`method`/`inboundMessage` не используется) |
| `Part`      | Всегда выполняет тест; дочерних тестов иметь не может                                                                    |

`Case` без `Part` и любой `Part` обязаны иметь `bean`/`method` или `inboundMessage`. Иначе тест падает с ошибкой
`Test "<полное имя>" has no bean method call`.

Валидация структуры
-------------------

Фреймворк проверяет иерархию при запуске:

| Нарушение                    | Текст ошибки                                                        |
|------------------------------|---------------------------------------------------------------------|
| Корень не `Container`        | `Root <test> must be of type="Container"`                           |
| `Case` не внутри `Container` | `<test type="Case"> can only be a child of <test type="Container">` |
| `Part` не внутри `Case`      | `<test type="Part"> can only be a child of <test type="Case">`      |
| Лист без действия            | `Test "<полное имя>" has no bean method call`                       |

Состояние и наследование
------------------------

### Что происходит между тестами

* Перед каждым `Case` объявленное состояние хранилищ восстанавливается: действуют `init` кейса и унаследованные `init` контейнеров, а изменения приложения из предыдущего кейса в следующий не переходят. Если в файле нет ни одного `init` хранилищ, фреймворк их не трогает. Внутри одного `Case` части делят состояние: изменения предыдущих `Part` видны следующим. `diff` считается от состояния после применения `init`.
* В начале каждого `Case` сбрасываются счётчики `stubCall` и `webStubCall`: кейс снова начинает с первого результата. `Part` одного `Case` продолжают общую последовательность.
* `init` объявляется в любом тесте и наследуется сверху вниз: в `Container` действует на всё поддерево, в `Case` --- на все его `Part`, в `Part` --- накапливается до конца кейса. Подробнее --- в [Инициализации](Initialization.md).

### Как работает наследование

Настройки наследуются **сверху вниз** по иерархии:

```
xml  
<test type="Container" name="модуль">  
    <!-- Настройки этого контейнера применятся ко всем кейсам внутри -->  
    <init>  
        <!-- Конкретные действия инициализации описаны в отдельном разделе -->  
    </init>  
    
    <test type="Case" name="кейс1">  
        <!-- Настройки из parent применены; кейс объявляет своё состояние через init -->  
        <bean>service</bean>  
        <method>test1</method>  
    </test>  
    
    <test type="Case" name="кейс2">  
        <!-- Настройки из parent применены; кейс объявляет своё состояние через init -->  
        <bean>service</bean>  
        <method>test2</method>  
    </test>  
</test>  

```

### Поведение `TestCase`

Каждый `TestCase`:

1. **Наследует настройки** от всех родительских `Container` (цепочка до корня)
2. **Сбрасывает счётчики стабов** перед выполнением
3. **Выполняет тест или группирует `Part`** --- свои `bean`/`method` и `inboundMessage` кейс с `Part` не использует

```
xml  
<test type="Container" name="группа">  
    <init>  
        <!-- Настройки инициализации, применяемые ко всем кейсам -->  
    </init>  
    
    <test type="Case" name="созданиеЗаказа">  
        <!-- Настройки из parent применены -->  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <test type="Case" name="оплатаЗаказа">  
        <!-- Настройки из parent применены -->  
        <!-- Данные предыдущего кейса не переходят: состояние задаётся через init -->  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
</test>  

```

### Поведение `TestPart`

`TestPart` внутри одного `TestCase`:

1. **Наследуют настройки** от родительского `Case` и всех `Container`; своё объявление `init` в `Part` накапливается до конца кейса
2. **Не получают сброс состояния** --- делят окружение с другими `Part`
3. **Выполняются последовательно** --- каждый `Part` видит изменения от предыдущих

```
xml  
<test type="Case" name="многошаговыйСценарий">  
    <!-- Настройки кейса применяются один раз перед всеми Part -->  
    <init>  
        <!-- Настройки инициализации -->  
    </init>  
    
    <test type="Part" name="шаг1">  
        <!-- Таблица очищена перед шагом 1 (из init) -->  
        <bean>orderService</bean>  
        <method>create</method>  
        <!-- После выполнения: в таблице есть новый заказ -->  
    </test>  
    
    <test type="Part" name="шаг2">  
        <!-- Таблица НЕ очищается между шагами -->  
        <!-- Видит заказ, созданный в шаге 1 -->  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
    
    <test type="Part" name="шаг3">  
        <!-- Таблица НЕ очищается между шагами -->  
        <!-- Видит заказ и оплату из предыдущих шагов -->  
        <bean>deliveryService</bean>  
        <method>ship</method>  
    </test>  
</test>  

```

### Сравнение `Case` vs `Part`

| Характеристика                       | `TestCase`                            | `TestPart`                                         |
|--------------------------------------|---------------------------------------|----------------------------------------------------|
| Наследование настроек `init`         | От всех родителей                     | От всех родителей (свой `init` --- до конца кейса) |
| Сброс счётчиков стабов               | **Да** (перед каждым кейсом)          | **Нет** (продолжают последовательность кейса)      |
| Состояние хранилищ от прошлых тестов | **Нет** (восстанавливается по `init`) | **Да** (от предыдущих `Part` того же `Case`)       |
| Когда использовать                   | Самостоятельные сценарии              | Многошаговые сценарии с зависимостями              |

### Пример: когда использовать `Case`, когда `Part`

**Используйте отдельные `Case`** для самостоятельных сценариев; нужное состояние объявляйте в `init`:

```
xml  
<test type="Container" name="orderTests">  
    <init>  
        <!-- Настройки, применяемые ко всем кейсам -->  
    </init>  
    
    <!-- Кейс объявляет нужное состояние через init -->  
    <test type="Case" name="созданиеЗаказа">  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <test type="Case" name="удалениеЗаказа">  
        <!-- Данные предыдущего кейса не переходят; состояние --- через init -->  
        <bean>orderService</bean>  
        <method>delete</method>  
    </test>  
    
    <test type="Case" name="поискЗаказа">  
        <!-- Данные предыдущего кейса не переходят; состояние --- через init -->  
        <bean>orderService</bean>  
        <method>find</method>  
    </test>  
</test>  

```

**Используйте `Part`** для зависимых шагов одного сценария:

```
xml  
<test type="Case" name="полныйЦиклЗаказа">  
    <init>  
        <!-- Настройки применяются один раз перед всеми Part -->  
    </init>  
    
    <!-- Шаг 1: создаёт заказ -->  
    <test type="Part" name="создание">  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <!-- Шаг 2: использует результат шага 1 -->  
    <test type="Part" name="оплата">  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
    
    <!-- Шаг 3: использует результаты шагов 1-2 -->  
    <test type="Part" name="доставка">  
        <bean>deliveryService</bean>  
        <method>ship</method>  
    </test>  
</test>  

```

Атрибуты теста
--------------

| Атрибут    | Тип     | Обязательный         | Описание                                                             |
|------------|---------|----------------------|----------------------------------------------------------------------|
| `type`     | String  | **Да**               | Тип теста: `Container`, `Case`, `Part`                               |
| `name`     | String  | **Да** (кроме корня) | Имя теста (отображается в отчёте JUnit, используется для фильтрации) |
| `disabled` | Boolean | Нет                  | Отключить тест (`true`/`false`, по умолчанию `false`)                |

### Наследование `disabled`

Если родитель отключен, все дочерние тесты также пропускаются:

```
xml  
<test type="Container" name="группа" disabled="true">  
    <!-- Все тесты внутри будут пропущены -->  
    <test type="Case" name="тест1">...</test>  
    <test type="Case" name="тест2">...</test>  
</test>  

```

Поля теста
----------

| Поле              | Тип                   | Описание                                                       |
|-------------------|-----------------------|----------------------------------------------------------------|
| `bean`            | String                | Имя Spring-бина для вызова метода                              |
| `method`          | String                | Имя метода для вызова                                          |
| `args`            | List<Object>          | Аргументы метода (повторяющиеся `<arg>`)                       |
| `result`          | Object                | Ожидаемый результат выполнения                                 |
| `stubCall`        | List                  | Ожидаемые вызовы стабов (`<stubCall>`)                         |
| `webStubCall`     | List                  | Ожидаемые HTTP-вызовы web-стабов (`<webStubCall>`)             |
| `inboundMessage`  | AbstractMessage       | Входящее сообщение, запускающее тест (`<inboundMessage>`)      |
| `outboundMessage` | List<AbstractMessage> | Ожидаемые исходящие сообщения (`<outboundMessage>`)            |
| `diff`            | List<StorageDiff>     | Ожидаемые изменения хранилищ (`<diff>`)                        |
| `custom`          | Map                   | Пользовательские данные для теста                              |
| `init`            | List<TestInit>        | Инициализация перед тестом (`<init>`)                          |
| `before`/`after`  | List<TestHook>        | Хуки до/после теста (`<before>`/`<after>`)                     |

💡 **Примечание:** Детальное описание полей `init`, `before`/`after`, `stubCall` и `diff` представлено в
[Инициализации](Initialization.md), [Стабах](Stubs.md) и [Изменениях хранилищ](Storage-Diff.md).

Примеры
-------

### Минимальный тест

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <test type="Case" name="минимальный">  
        <bean>service</bean>  
        <method>run</method>  
        <result>ok</result>  
    </test>  
</test>  

```

### Вложенные контейнеры

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <test type="Container" name="модульА">  
        <test type="Case" name="сценарий1">  
            <bean>serviceA</bean>  
            <method>method1</method>  
        </test>  
        <test type="Case" name="сценарий2">  
            <bean>serviceA</bean>  
            <method>method2</method>  
        </test>  
    </test>  
    <test type="Container" name="модульБ">  
        <test type="Case" name="сценарий1">  
            <bean>serviceB</bean>  
            <method>method1</method>  
        </test>  
    </test>  
</test>  

```

### Смешанная структура

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <!-- Простой тест-кейс -->  
    <test type="Case" name="простойТест">  
        <bean>service</bean>  
        <method>simple</method>  
        <result>result</result>  
    </test>  
    
    <!-- Контейнер с группой тестов -->  
    <test type="Container" name="группаСложных">  
        <test type="Case" name="многошаговый">  
            <test type="Part" name="шаг1">  
                <bean>service</bean>  
                <method>step1</method>  
            </test>  
            <test type="Part" name="шаг2">  
                <bean>service</bean>  
                <method>step2</method>  
            </test>  
        </test>  
        <test type="Case" name="ещёОдинПростой">  
            <bean>service</bean>  
            <method>another</method>  
        </test>  
    </test>  
</test>  

```

Фильтрация тестов
-----------------

Можно запускать только определённые тесты по пути имён от корня:

```
java  
@TestFactory  
Stream<DynamicNode> tests() throws Exception {  
    // Запустить только: Container → "модульА" → "сценарий1"  
    return dynamicTestBuilder.build("tests/all.xml", List.of("модульА", "сценарий1"));  
}  

```

### Как работает фильтр

Фильтр выбирает **путь от корня** по именам тестов:

```
xml  
<test type="Container">  
    <test type="Container" name="модульА">  
        <test type="Case" name="сценарий1">...</test>  
        <test type="Case" name="сценарий2">...</test>  
    </test>  
    <test type="Container" name="модульБ">  
        <test type="Case" name="сценарий1">...</test>  
    </test>  
</test>  

```

```
java  
// Запустит только "модульА" → "сценарий1"  
dynamicTestBuilder.build("tests/all.xml", List.of("модульА", "сценарий1"));  

// Запустит только "модульБ" → "сценарий1"  
dynamicTestBuilder.build("tests/all.xml", List.of("модульБ", "сценарий1"));  

// Запустит всё поддерево "модульА" (список имён можно не доводить до листа)  
dynamicTestBuilder.build("tests/all.xml", List.of("модульА"));  

// Запустит всё (пустой фильтр = все тесты)  
dynamicTestBuilder.build("tests/all.xml");  

```

### Полное имя теста

Фреймворк формирует полное имя теста из всех родителей:

```
xml  
<test type="Container" name="модульА">  
    <test type="Case" name="сценарий1">  
        <test type="Part" name="шаг1">...</test>  
    </test>  
</test>  

```

Полное имя: `"модульА", "сценарий1", "шаг1"`  
Это имя отображается в отчётах JUnit и используется для фильтрации.

Зачем такая иерархия?
---------------------

| Причина                    | Объяснение                                                                                           |
|----------------------------|------------------------------------------------------------------------------------------------------|
| **Логическая группировка** | `Container` позволяет объединять связанные сценарии (по модулю, функциональности, API)               |
| **Частичное выполнение**   | Можно запускать отдельные ветки через фильтр имён в `DynamicTestBuilder.build(path, allowedNames)`   |
| **Сброс стабов**           | Каждый `Case` начинает с первого результата `stubCall`; `Part` одного кейса делят последовательность |
| **Зависимые шаги**         | `Part` внутри `Case` делят состояние --- удобно для многошаговых сценариев                           |
| **Наследование настроек**  | `init` и другие настройки наследуются сверху вниз, уменьшая дублирование                             |
| **Читаемость**             | Иерархия отражает структуру бизнес-сценариев (группа → сценарий → шаг)                               |
| **Отчётность**             | JUnit отображает иерархию в отчётах, упрощая навигацию по результатам                                |
