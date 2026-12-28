ZooKeeper Integration Testing
=============================

[English version](../../en/zookeeper/README.md)

Модуль позволяет тестировать приложение, которое работает с ZooKeeper: декларативно
подготавливать дерево znodes, выполнять сценарий и автоматически сравнивать состояние дерева
до и после теста.

Фреймворк открывает **собственную сессию ZooKeeper** и не использует клиент приложения
(Curator, ZooKeeper, Spring Cloud Zookeeper). Поэтому библиотека, которой пользуется SUT,
не важна.

Как это работает
----------------

1. **Подготовка данных.** Перед тестом применяется `<init type="KeyValueStorageInit" name="...">`:
   объявленные узлы создаются, лишние узлы управляемого поддерева удаляются. После полного
   применения baseline для проверки известен без повторного чтения.
2. **Выполнение теста.** SUT создаёт, изменяет или удаляет znodes, ставит watch-и.
3. **Чтение состояния.** После теста фреймворк проверяет изменения через watch и
   barrier-запись и читает только изменившиеся пути батчем и без повторного `sync`. Без watch
   он синхронизируется с сервером и читает управляемое поддерево уровнями: один batch-запрос
   на уровень, а не по запросу на узел. Аддитивное объявление внутри `Part` применяется только
   к своим узлам и накладывается на известное дерево. Неизменённое поддерево не читается, а
   события записей init/`clearAll`, построивших baseline, не вызывают повторного чтения.
4. **Проверка.** Разница между снимками сравнивается с `<diff>`; отчёт показывает
   `insert`, `update` и `delete` по путям.

ZooKeeper не публикует журнал watch-событий для стороннего клиента: фреймворк видит только
итоговое состояние. Реакцию приложения на watch нужно ждать через wait-completion
(`@MethodCountingAwait`, `@MethodPairAwait` и т.п.).

Подключение
-----------

```java
@EnableTestZookeeper
@SpringBootTest
@ActiveProfiles("test")
public class ZookeeperIntegrationTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    public ZookeeperIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("tests/zookeeper.xml");
    }
}
```

`@EnableTestZookeeper` активирует контейнер, объявленный в конфигурации:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
```

По умолчанию используется образ `zookeeper:3.9.7` и порт `2181`. Контейнер публикует
`host`, `port` и `connect-string`; приложение может ссылаться на них:

```yaml
spring:
  cloud:
    zookeeper:
      connect-string: ${integration.testing.zookeeper.connections.zk.connect-string}
```

Для внешнего ZooKeeper задайте `connect-string` или `host`. Если в подключении есть блок
`container`, отключите контейнер через `container.enabled: false`: при `enabled: true` (по
умолчанию) контейнер запускается даже при заданных `connect-string` или `host`. Без блока
`container` заданный `connect-string` или `host` уже делает подключение внешним.

Завершение
----------

При закрытии Spring-контекста модуль закрывает change tracker и клиенты ZooKeeper, пока контейнер
ещё доступен, а контейнер освобождает после обычных бинов; уже созданные бины `ZooKeeper`
приложения закрываются в фоновых потоках, чтобы не ждать session timeout.

При завершении JUnit-сессии probe останавливает только контейнеры, не занятые ни одним контекстом
приложения; контейнеры кэшированных Spring-контекстов останавливаются при закрытии этих
контекстов. Отдельный JUnit extension не нужен: этот же порядок действует в тестах приложений,
которые используют модуль.

Быстрый старт
-------------

```xml
<test type="Container" name="ZooKeeper">
    <init type="KeyValueStorageInit" name="zk"/>

    <test type="Case" name="Сервис записывает конфигурацию">
        <bean>configService</bean>
        <method>activate</method>

        <diff storage="zk">
            <insert key="/test/config">ACTIVE</insert>
        </diff>
    </test>
</test>
```

Инициализация
-------------

Декларация — это полное содержимое управляемого поддерева. На границе контейнера или кейса
лишние узлы удаляются, объявленные создаются или обновляются. Внутри `Part` объявление
аддитивно: оно только добавляет или изменяет свои узлы.

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/config" type="ZookeeperNode">
            <data type="LinkedHashMap">
                <mode>ACTIVE</mode>
            </data>
        </entry>
        <entry key="/test/leader" type="ZookeeperNode">
            <data>node-1</data>
            <ephemeral>true</ephemeral>
        </entry>
        <entry key="/test/lock" type="ZookeeperNode"/>
    </map>
</init>
```

Пустой `<init type="KeyValueStorageInit" name="zk"/>` объявляет управляемое поддерево пустым.
Сам `root-path` не удаляется.

Формат diff
-----------

| Запись                                                        | Значение               |
|---------------------------------------------------------------|------------------------|
| `<insert key="/test/config">ACTIVE</insert>`                  | узел создан            |
| `<update key="/test/config">DONE</update>`                    | данные изменены        |
| `<delete key="/test/config"/>`                                | узел удалён            |
| `<insert key="/test/leader" ephemeral="true">node-1</insert>` | создан ephemeral-узел  |
| `<insert key="/test/lock" noData="true"/>`                    | создан узел без данных |

`noData="true"` отличает узел без данных от узла с пустыми данными.
По умолчанию удаление поддерева сворачивается в один `delete` верхнего узла
(`collapse-deleted-subtrees: false` отключает это).

Безопасность и изоляция
-----------------------

* `root-path` — граница управления; по умолчанию `/`. В общем ZooKeeper обязательно
  задайте отдельное поддерево.
* Поддеревья `/zookeeper` и `/.integration-testing-zookeeper` защищены всегда.
* `ignore: true` у схемы пути полностью выводит поддерево из управления: его не видно в diff,
  оно не очищается и не может быть объявлено.
* Данные вне `root-path` не читаются и не изменяются.

Serde
-----

Данные узла могут быть строкой, JSON, XML, YAML или сырыми байтами. Схема выбирается по
самому длинному префиксу пути:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/locks]":
              ignore: true
```

В YAML ключи с `/` записываются в скобках: `"[/test/config]"`.
Поддерживаются `type`, `bean-ref`, `target-class`, `object-mapper-ref`,
`binary-envelope` и `excluded-fields`.

Watch и асинхронность
---------------------

Watch-и выполняются на стороне SUT. Если обработчик пишет в ZooKeeper, дождитесь его
завершения штатным wait-completion:

```java
@MethodCountingAwait(
        pointcut = "t.name('com.example.ConfigWatcher') && m.name('onEvent')")
```

После действия фреймворк дожидается watch-событий через barrier-запись и читает изменившиеся
пути; без watch он отправляет `sync` и читает дерево. Поэтому записи, которые уже произошли,
видны в diff.

Ограничения
-----------

* Контейнер — один сервер; ансамбль не эмулируется.
* `sequential`-узлы создаются сервером; их точные имена зависят от счётчика родителя.
  Для технических поддеревьев используйте `ignore` и проверяйте поведение SUT.
* Пакетное чтение использует read-only `multi` и требует ZooKeeper 3.6+; образ модуля — 3.9.7.
  Матрица совместимости проверяет клиенты 3.6.4–3.9.7.
* ACL, TTL/container-узлы и SASL пока не имеют декларативного синтаксиса. Контейнер
  запускается с `zookeeper.extendedTypesEnabled=true`, поэтому SUT может использовать
  extended types.
* TLS задаётся JVM-свойствами ZooKeeper и не настраивается отдельным подключением.

Дальше
------

* **[Конфигурация](Configuration.md)** — подключения, контейнеры, `root-path` и схемы путей.
* **[Данные и diff](Data-and-Diff.md)** — `ZookeeperNode`, ephemeral-узлы, serde и типовые сценарии.

---
[← На главную](../README.md)
