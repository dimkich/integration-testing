# Аннотация `@JsonMapAsEntries`

[English version](../en/JsonMapAsEntries.md)

Аннотация `@JsonMapAsEntries` — инструмент управления представлением коллекций (`Map`, `Iterable`, `Iterator`) в
формате XML. Она позволяет отойти от стандартного маппинга в сторону списочных структур, что необходимо для
работы с атрибутами и сложными объектами в качестве ключей в XML.

## 1. Параметры конфигурации

| Параметр             | Тип           | Описание                                                                                                                                                                                                                                 |
|----------------------|---------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **`entryFormat`**    | `EntryFormat` | **Обязателен**. Определяет визуализацию ключа: `KEY_AS_ATTRIBUTE` или `KEY_AS_ELEMENT`.                                                                                                                                                  |
| **`entriesWrapped`** | `boolean`     | Если `true`, записи помещаются в контейнер с именем поля или типа (например, `<bids>`), каждая запись — в `<entry>`. Если `false` (по умолчанию), каждая запись пишется отдельным элементом с именем поля (например, `<bid key="...">`). |

## 2. Форматы записи (`EntryFormat`)

### 2.1. KEY_AS_ATTRIBUTE

Ключ мапы записывается в XML-атрибут `key`. Рекомендуется для простых типов (`String`, `Number`, `BigDecimal`).

```java
@JsonMapAsEntries(entryFormat = EntryFormat.KEY_AS_ATTRIBUTE)
private Map<String, String> properties;
```

Результат (XML):

```xml
<properties key="color">red</properties>
<properties key="size">large</properties>
```

### 2.2. KEY_AS_ELEMENT

Ключ записывается как вложенный элемент `<key>`. Используется для сложных объектов (POJO).

```java
@JsonMapAsEntries(entryFormat = EntryFormat.KEY_AS_ELEMENT)
private Map<Object, Object> data;
```

Результат (XML):

```xml
<data>
    <key type="UserKey"><id>101</id></key>
    <value>Active</value>
</data>
```

## 3. Специализированные пресеты (LinkedHashMap)

В библиотеке предусмотрены готовые классы, которые уже настроены через `@JsonMapAsEntries`. Они обеспечивают
предсказуемый XML-вывод и сохраняют порядок вставки элементов.

### 3.1. `LinkedHashMapStringObject<K, V>`

Конфигурация: `KEY_AS_ATTRIBUTE` + `entriesWrapped = true`.
Предназначен для мап с простыми ключами и произвольными значениями.

```xml
<bids>
    <entry key="1.20" type="BigDecimal">10.5</entry>
    <entry key="1.35" type="BigDecimal">12</entry>
</bids>
```

### 3.2. `LinkedHashMapObjectObject<K, V>`

Конфигурация: `KEY_AS_ELEMENT` + `entriesWrapped = true`.
Предназначен для мап, где ключами являются сложные объекты.

```xml
<orders>
    <entry>
        <key type="OrderKey">
            <id>123</id>
        </key>
        <value>Confirmed</value>
    </entry>
</orders>
```

## 4. Особенности работы с итераторами

Аннотация поддерживает `Iterator` и `Iterable` с элементами `Map.Entry`: при чтении XML в поле типа `Iterator`
создаётся `ResettableIterator`, поэтому итератор можно сериализовать несколько раз (например, для записи в логи и
последующего использования в ассертах теста) без потери данных. Подробнее — в разделе
[Многоразовый итератор](ResettableIterator.md).

## 5. Область применения

1. **Поля (FIELD)**: Индивидуальная настройка мап внутри DTO.
2. **Классы (TYPE)**: Глобальная настройка формата для всех наследников (используется в пресетах).
3. **Наследование**: Аннотация на базовом типе или его поле действует и в наследниках.
