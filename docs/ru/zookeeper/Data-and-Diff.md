Данные и diff
=============

[English version](../../en/zookeeper/Data-and-Diff.md)

Инициализация
-------------

Для ZooKeeper используется стандартный `KeyValueStorageInit`. Ключ карты — абсолютный путь
znode, значение — данные узла или полный `ZookeeperNode`.

### Сокращённая запись

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/status">ACTIVE</entry>
        <entry key="/test/part">ONE</entry>
    </map>
</init>
```

Значение передаётся в serde, настроенный для пути. Для строки по умолчанию это обычная
строка; для JSON-схемы — структура, которая будет сериализована в JSON.

### Полная запись

```xml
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
```

* `<data>` — данные узла; отсутствие `<data>` означает узел без данных, `<data></data>` —
  пустые данные;
* `<ephemeral>true</ephemeral>` — создать ephemeral-узел.

Ephemeral-узел, объявленный в init, принадлежит **сессии фреймворка**. Он живёт, пока
жив тестовый контекст, и исчезает при закрытии сессии. Это удобно, чтобы смоделировать
другого живого участника (lease, discovery, lock), но нельзя проверить сценарий
«узел исчез после закрытия сессии SUT» на узле, созданном фреймворком.

Полное и аддитивное применение
------------------------------

* На границе контейнера или кейса объявление **полное**: лишние узлы управляемого
  поддерева удаляются, объявленные создаются или обновляются.
* Внутри `Part` объявление **аддитивное**: создаются и обновляются только узлы этой
  части, ничего не удаляется.
* Пустое объявление `name="zk"` очищает управляемое поддерево, но не сам `root-path`.
* Неявные родители создаются как persistent-узлы; их данные не перезаписываются, если
  родитель не объявлен явно.
* Повторное полное объявление сравнивается с текущим деревом, поэтому неизменённые узлы
  не перезаписываются.
* При `watch-changes: true` (по умолчанию) фреймворк следит за управляемым поддеревом и
  читает только изменившиеся пути; без изменений дерево не читается. `watch-changes: false`
  отключает техническую ноду `/.integration-testing-zookeeper` и возвращает полное
  чтение дерева.

Diff
----

```xml
<diff storage="zk">
    <insert key="/test/config">ACTIVE</insert>
    <update key="/test/status">DONE</update>
    <delete key="/test/old"/>
    <insert key="/test/leader" ephemeral="true">node-1</insert>
    <insert key="/test/lock" noData="true"/>
</diff>
```

| Запись             | Смысл                                        |
|--------------------|----------------------------------------------|
| `insert`           | узел появился                                |
| `update`           | данные узла изменились                       |
| `delete`           | узел исчез                                   |
| `ephemeral="true"` | узел ephemeral                               |
| `noData="true"`    | узел без данных; отличается от пустых данных |

Пустые данные (`""`) пишутся как `<insert key="/test/empty"></insert>`, узел без данных —
как `<insert key="/test/lock" noData="true"/>`.

### Удаление поддерева

По умолчанию удаление поддерева сворачивается в один `delete` верхнего узла:

```xml
<delete key="/test/subtree"/>
```

Все потомки подразумеваются. Если нужна детализация по каждому узлу, задайте
`collapse-deleted-subtrees: false` в подключении.

### Изоляция и игнорирование

* Всё вне `root-path` не читается и не изменяется.
* Поддеревья `/zookeeper` и `/.integration-testing-zookeeper` защищены всегда.
* `ignore: true` у схемы пути полностью выводит поддерево из управления: его нет в diff,
  оно не очищается, объявлять узлы под ним нельзя.

Serde
-----

Данные узла могут быть строкой, JSON, XML, YAML или сырыми байтами. Пример JSON-узла:

```yaml
schemas:
  "[/test/config]":
    type: json
    target-class: com.example.AppConfig
```

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/config" type="ZookeeperNode">
            <data type="AppConfig">
                <mode>ACTIVE</mode>
            </data>
        </entry>
    </map>
</init>
```

Diff для изменённого JSON-узла пишет только изменённые поля:

```xml
<update key="/test/config" type="AppConfig">
    <mode>DRAIN</mode>
</update>
```

Для `bytes` используйте `type: bytes` и Base64 в XML (`type="byte[]"`).
`excluded-fields` убирает технические поля из сравнения.

Watch и асинхронная обработка
-----------------------------

ZooKeeper не хранит watch-события для стороннего наблюдателя: фреймворк видит только
итоговое дерево. Если SUT реагирует на watch и пишет результат в ZooKeeper, дождитесь
обработчика штатным wait-completion:

```java
@MethodCountingAwait(
        pointcut = "t.name('com.example.ConfigWatcher') && m.name('onEvent')")
```

После действия фреймворк дожидается watch-событий через barrier-запись и читает изменившиеся
пути; без watch он отправляет `sync` и читает дерево. Поэтому записи, которые уже произошли,
попадают в diff.

Типовые сценарии
----------------

### Конфигурация

1. Объявите конфигурационный узел в `<init>`.
2. Вызовите метод сервиса.
3. Проверьте `<diff>` и обновление бина через wait-completion.

### Другой живой участник

Объявите ephemeral-узел в `<init>` — генератор/registry увидит занятый id или
зарегистрированный экземпляр. Для сценариев, где участник должен сам реагировать на
события (leader election, lock contention), используйте реальный второй клиент в тестовом
бине: статический узел не участвует в протоколе.

### Lease (например, Snowflake)

* Держите lease-дерево в отдельном `root-path`.
* Закрывайте клиента/синглтон SUT после кейса; одного сброса ZK недостаточно, потому что
  генератор может продолжать жить с локальным lease.
* Ephemeral lease исчезает вместе с сессией, поэтому для фиксированных имён
  освободившийся nodeId переиспользуется.
* Для sequential-узлов не утверждайте конкретный id: суффикс зависит от счётчика
  родителя. Проверяйте инварианты (уникальность, наличие lease, отсутствие коллизий) или
  используйте `ignore`.

### Service discovery

Ephemeral-узлы регистрации видны в diff с `ephemeral="true"`. Для deregistration
закройте сессию участника и дождитесь реакции discovery через wait-completion.

---
[← На главную](../README.md)
