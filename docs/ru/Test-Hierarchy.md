Иерархия тестов
===============

[English version](../en/Test-Hierarchy.md)

Структура тестов
----------------

Тесты организуются в дерево из контейнеров, кейсов и шагов:

```text
<test type="Container">                  корень файла, name можно не указывать
├── <test type="Container" name="...">   вложенный контейнер
│   └── <test type="Case" name="...">    тест-кейс
│       └── <test type="Part" name="..."> шаг кейса
└── <test type="Case" name="...">
    └── <test type="Part" name="...">
```

Контейнеры можно вкладывать на любую глубину. Исполняемый лист дерева --- это `Case`
без `Part` или любой `Part`.

Типы тестов
-----------

| Тип         | Где находится                 | Что содержит                            | Что выполняет                                                                                   |
|-------------|-------------------------------|-----------------------------------------|-------------------------------------------------------------------------------------------------|
| `Container` | корень или внутри `Container` | вложенные `Container` и `Case`          | ничего: группирует тесты и задаёт общие настройки                                               |
| `Case`      | только внутри `Container`     | действие или `Part`                     | действие; если есть `Part`, только группирует шаги, а собственное действие кейса игнорируется   |
| `Part`      | только внутри `Case`          | действие, дочерних тестов нет           | всегда выполняет действие                                                                       |

Правила иерархии
----------------

1. **Корень файла --- `Container`.**

   ```xml
   <!-- ✅ Корень — Container -->
   <test type="Container">
       <test type="Case" name="создание заказа">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>

   <!-- ❌ Корень должен быть Container -->
   <test type="Case" name="создание заказа">
       <bean>orderService</bean>
       <method>create</method>
   </test>
   ```

2. **`name` указывается у всех тестов, кроме корня.** По имени тест отображается в отчёте JUnit,
   выбирается фильтром и входит в полное имя.

   ```xml
   <!-- ✅ name у контейнера и кейса -->
   <test type="Container">
       <test type="Container" name="заказы">
           <test type="Case" name="создание заказа">
               <bean>orderService</bean>
               <method>create</method>
           </test>
       </test>
   </test>

   <!-- ❌ У кейса нет name -->
   <test type="Container">
       <test type="Case">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>
   ```

3. **`Case` может быть только внутри `Container`.**

   ```xml
   <!-- ✅ Case внутри Container -->
   <test type="Container">
       <test type="Case" name="создание заказа">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>

   <!-- ❌ Case внутри Case -->
   <test type="Container">
       <test type="Case" name="оформление заказа">
           <test type="Case" name="создание заказа">
               <bean>orderService</bean>
               <method>create</method>
           </test>
       </test>
   </test>
   ```

4. **`Part` может быть только внутри `Case`.**

   ```xml
   <!-- ✅ Part внутри Case -->
   <test type="Container">
       <test type="Case" name="оформление заказа">
           <test type="Part" name="создание">
               <bean>orderService</bean>
               <method>create</method>
           </test>
           <test type="Part" name="оплата">
               <bean>paymentService</bean>
               <method>pay</method>
           </test>
       </test>
   </test>

   <!-- ❌ Part внутри Container -->
   <test type="Container">
       <test type="Part" name="создание">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>
   ```

5. **У исполняемого листа должно быть действие.** `Case` без `Part` и любой `Part` обязаны
   вызывать метод бина или отправлять входящее сообщение.

   ```xml
   <!-- ❌ У кейса без Part нет действия -->
   <test type="Container">
       <test type="Case" name="пустой кейс"/>
   </test>
   ```

### Проверка структуры

При выполнении фреймворк проверяет иерархию и сообщает о нарушении понятной ошибкой:

| Нарушение                    | Текст ошибки                                                        |
|------------------------------|---------------------------------------------------------------------|
| Корень не `Container`        | `Root <test> must be of type="Container"`                           |
| `Case` не внутри `Container` | `<test type="Case"> can only be a child of <test type="Container">` |
| `Part` не внутри `Case`      | `<test type="Part"> can only be a child of <test type="Case">`      |
| Лист без действия            | `Test "<полное имя>" has no bean method call`                       |

Способы запуска теста
---------------------

Тест запускает действие одним из двух способов:

1. **Вызов метода Spring-бина** --- `<bean>` и `<method>` с аргументами `<arg>` и ожидаемым
   результатом `<result>`.
2. **Отправка входящего сообщения** --- `<inboundMessage type="...">`.

```xml
<!-- 1. Вызов метода бина -->
<test type="Container">
    <test type="Case" name="приветствие">
        <bean>greetingService</bean>
        <method>greet</method>
        <arg>Мир</arg>
        <result>Привет, Мир!</result>
    </test>
</test>

<!-- 2. Отправка входящего сообщения -->
<test type="Container">
    <test type="Case" name="обработка заказа">
        <inboundMessage type="KafkaRecord" connection="kafka1" topic="order-in">
            <key>order-1</key>
            <value>{"orderId": 1}</value>
        </inboundMessage>
        <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">
            <key>order-1</key>
            <value>{"orderId": 1, "status": "PROCESSED"}</value>
        </outboundMessage>
    </test>
</test>
```

⚠️ **Важно:** `bean`/`method` и `inboundMessage` --- взаимоисключающие способы запуска. Если
указан `inboundMessage`, фреймворк только отправляет сообщение и не вызывает `bean`/`method`.
Результат проверяется через `<outboundMessage>` и `<diff>`; описание типа сообщения и его
атрибутов --- в документации соответствующего модуля (Kafka, Redis, Web).

Состояние и наследование
------------------------

`init` задаёт **целевое состояние** окружения: данные в БД, ключи кэша, время, свойства бинов
и т.п. Это не разовое действие перед одним тестом: фреймворк приводит окружение к объявленному
состоянию и восстанавливает его, даже если тест успел его изменить. По умолчанию состояние
восстанавливается перед каждым `Case` в поддереве объявления; атрибут `applyTo` позволяет
выбрать другой уровень.

### Как наследуется `init`

* В `Container` объявление действует на всё поддерево: состояние восстанавливается перед
  каждым `Case` этого поддерева, включая вложенные контейнеры.
* В `Case` объявление дополняет унаследованное от контейнеров и действует на этот кейс и все его `Part`.
* В `Part` объявление дополняет состояние начиная с этой части до конца кейса и не переходит
  в следующий `Case`.
* Более вложенное объявление дополняет или перекрывает унаследованное для тех же настроек.
* `applyTo` задаёт уровень явно: `TestCase` --- перед каждым кейсом, `TestPart` --- перед
  каждой частью, `TestLeaf` --- перед каждым исполняемым листом (отдельным `Case` и каждым
  `Part`). Полный список и правила слияния --- в [Инициализации](Initialization.md).

В начале каждого `Case` также сбрасываются счётчики `stubCall` и `webStubCall`: кейс снова
начинает с первого результата, а `Part` одного кейса продолжают общую последовательность.

### Хранилища и `diff`

* `SqlStorageInit` управляет только перечисленными таблицами.
* `KeyValueStorageInit` и `S3StorageInit` на уровне контейнера или кейса задают полное
  содержимое хранилища (лишние ключи и объекты удаляются), а в `Part` только добавляют или
  обновляют объявленное.
* Если в файле нет ни одного `init` данного вида хранилищ, фреймворк это хранилище не трогает.
* `diff` исполняемого листа считается от состояния после применения его `init` и до действия.
  Внутри кейса каждая часть сравнивается с состоянием после предыдущей части.

### Пример: состояние восстанавливается между кейсами

```xml
<test type="Container">
    <!-- Состояние действует на все вложенные кейсы и восстанавливается перед каждым -->
    <init type="SqlStorageInit" name="dataSource">
        <tablesToClear>orders</tablesToClear>
    </init>

    <test type="Case" name="создание заказа">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <diff storage="dataSource">
            <insert key="orders/ORDER-1">
                <id>ORDER-1</id>
                <status>NEW</status>
            </insert>
        </diff>
    </test>

    <test type="Case" name="повторное создание с тем же номером">
        <!-- Таблица снова очищена, хотя предыдущий кейс добавил заказ -->
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <diff storage="dataSource">
            <insert key="orders/ORDER-1">
                <id>ORDER-1</id>
                <status>NEW</status>
            </insert>
        </diff>
    </test>
</test>
```

Оба кейса начинают с пустой таблицы `orders` и поэтому видят одинаковый `diff`: заказ,
созданный в первом кейсе, не остаётся во втором. Если убрать `SqlStorageInit`, таблица не
будет очищаться и повторное создание `ORDER-1` упрётся в существующую запись.

### Пример: шаги внутри кейса

```xml
<test type="Container">
    <test type="Case" name="полный цикл заказа">
        <!-- Очистка выполняется один раз перед первой частью кейса -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>orders</tablesToClear>
        </init>

        <test type="Part" name="создание">
            <bean>orderService</bean>
            <method>create</method>
            <arg>ORDER-1</arg>
            <diff storage="dataSource">
                <insert key="orders/ORDER-1">
                    <id>ORDER-1</id>
                    <status>NEW</status>
                </insert>
            </diff>
        </test>

        <test type="Part" name="оплата">
            <!-- Заказ из предыдущей части на месте: между частями таблица не очищается -->
            <bean>paymentService</bean>
            <method>pay</method>
            <arg>ORDER-1</arg>
            <diff storage="dataSource">
                <update key="orders/ORDER-1">
                    <status>PAID</status>
                </update>
            </diff>
        </test>
    </test>
</test>
```

Здесь `init` кейса применяется перед первой частью, а состояние хранилища переходит от
`создание` к `оплата` без сброса. `diff` второй части считается от состояния после первой,
поэтому в нём только изменение статуса. Этот `init` объявлен в самом кейсе, поэтому в
следующий `Case` он не переходит: если следующему кейсу нужна та же очистка, объявите её в
контейнере.

### Сравнение `Case` и `Part`

| Характеристика             | `Case`                                            | `Part`                                                |
|----------------------------|---------------------------------------------------|-------------------------------------------------------|
| Роль                       | самостоятельный тест или группа шагов             | один шаг многошагового сценария                       |
| Где находится              | только в `Container`                              | только в `Case`                                       |
| `init`                     | задаёт состояние кейса и дополняет унаследованное | дополняет состояние кейса с этой части до конца кейса |
| Состояние от других тестов | перед каждым кейсом восстанавливается по `init`   | сохраняется от предыдущих частей этого же кейса       |
| Счётчики стабов            | сбрасываются в начале кейса                       | продолжают последовательность кейса                   |
| Когда использовать         | независимые сценарии                              | зависимые шаги одного сценария                        |

Отдельные `Case` выбирайте, когда сценарии независимы и каждый сам объявляет нужное
состояние. `Part` выбирайте, когда шаги одного сценария должны видеть изменения друг друга.

Атрибуты теста
--------------

| Атрибут    | Тип     | Обязательный     | Описание                                                            |
|------------|---------|------------------|---------------------------------------------------------------------|
| `type`     | String  | Да               | Тип теста: `Container`, `Case`, `Part`                              |
| `name`     | String  | Да (кроме корня) | Имя теста: отображается в отчёте JUnit, используется для фильтрации |
| `disabled` | Boolean | Нет              | Отключить тест (`true`/`false`, по умолчанию `false`)               |

### Наследование `disabled`

Если родитель отключён, все дочерние тесты также пропускаются:

```xml
<test type="Container" name="заказы" disabled="true">
    <!-- Оба кейса будут пропущены -->
    <test type="Case" name="создание заказа">
        <bean>orderService</bean>
        <method>create</method>
    </test>
    <test type="Case" name="оплата заказа">
        <bean>paymentService</bean>
        <method>pay</method>
    </test>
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

💡 **Примечание:** Детальное описание полей `init`, `before`/`after`, `stubCall` и `diff`
представлено в [Инициализации](Initialization.md), [Стабах](Stubs.md) и
[Изменениях хранилищ](Storage-Diff.md).

Примеры
-------

### Минимальный файл

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Case" name="создание заказа">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <result>CR-42</result>
    </test>
</test>
```

### Вложенные контейнеры и многошаговый кейс

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Container" name="заказы">
        <test type="Case" name="создание заказа">
            <bean>orderService</bean>
            <method>create</method>
            <arg>ORDER-1</arg>
        </test>
        <test type="Case" name="оплата заказа">
            <test type="Part" name="списание">
                <bean>paymentService</bean>
                <method>pay</method>
                <arg>ORDER-1</arg>
            </test>
            <test type="Part" name="проверка статуса">
                <bean>orderService</bean>
                <method>getStatus</method>
                <arg>ORDER-1</arg>
                <result>PAID</result>
            </test>
        </test>
    </test>
    <test type="Container" name="доставка">
        <test type="Case" name="отгрузка заказа">
            <bean>deliveryService</bean>
            <method>ship</method>
            <arg>ORDER-1</arg>
        </test>
    </test>
</test>
```

Фильтрация тестов
-----------------

Можно запускать только определённые ветки дерева по пути имён от корня:

```java
@TestFactory
Stream<DynamicNode> tests() throws Exception {
    // Запустить только «заказы» → «создание заказа»
    return dynamicTestBuilder.build("tests/all.xml", List.of("заказы", "создание заказа"));
}
```

### Как работает фильтр

Фильтр выбирает **путь от корня** по именам тестов. Корень в путь не входит; вложенный
контейнер и кейс указываются в порядке вложенности. Если список имён заканчивается раньше
листа, запускается всё поддерево выбранного теста.

Для файла из примера «Вложенные контейнеры и многошаговый кейс»:

```java
// Только «заказы» → «создание заказа»
dynamicTestBuilder.build("tests/all.xml", List.of("заказы", "создание заказа"));

// Всё поддерево «заказы»
dynamicTestBuilder.build("tests/all.xml", List.of("заказы"));

// Только «доставка» → «отгрузка заказа»
dynamicTestBuilder.build("tests/all.xml", List.of("доставка", "отгрузка заказа"));

// Все тесты файла
dynamicTestBuilder.build("tests/all.xml");
```

### Полное имя теста

Фреймворк формирует полное имя из имён всех родителей и самого теста:

```xml
<test type="Container">
    <test type="Container" name="заказы">
        <test type="Case" name="оплата заказа">
            <test type="Part" name="списание">
                <bean>paymentService</bean>
                <method>pay</method>
            </test>
        </test>
    </test>
</test>
```

Полное имя: `"заказы", "оплата заказа", "списание"`. Оно отображается в отчётах JUnit и
используется для фильтрации.

Зачем такая иерархия?
---------------------

| Причина                      | Объяснение                                                                                                               |
|------------------------------|--------------------------------------------------------------------------------------------------------------------------|
| **Логическая группировка**   | `Container` объединяет связанные сценарии по модулю, функциональности или API                                            |
| **Частичное выполнение**     | Можно запускать отдельные ветки через фильтр имён в `DynamicTestBuilder.build(path, allowedNames)`                       |
| **Общие настройки**          | `init` в контейнере объявляется один раз и действует на всё поддерево без копирования                                    |
| **Восстановление состояния** | `init` задаёт состояние, которое восстанавливается перед каждым кейсом или на уровне `applyTo`, даже если тест его менял |
| **Зависимые шаги**           | `Part` внутри `Case` делят состояние --- удобно для многошаговых сценариев                                               |
| **Сброс стабов**             | Каждый `Case` начинает с первого результата `stubCall`; `Part` одного кейса делят последовательность                     |
| **Читаемость**               | Иерархия отражает структуру бизнес-сценариев (группа → сценарий → шаг)                                                   |
| **Отчётность**               | JUnit отображает иерархию в отчётах, упрощая навигацию по результатам                                                    |
