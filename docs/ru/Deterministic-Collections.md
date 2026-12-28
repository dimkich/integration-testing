# Детерминированные коллекции — `@DeterministicCollections`

[English version](../en/Deterministic-Collections.md)

Аннотация для интеграционных тестов, которая делает порядок обхода коллекций предсказуемым.
Она подменяет order-sensitive фабрики JDK и конструкторы `HashMap`/`HashSet` на их ordered-аналоги
(`LinkedHashMap`/`LinkedHashSet`) прямо в байткоде классов приложения.

## Зачем это нужно

Внутри JDK `Map.of`, `Map.ofEntries`, `Map.copyOf`, `Set.of`, `Set.copyOf` и
`Collectors.toUnmodifiableMap/Set` используют случайную соль (**SALT**), которая выбирается
заново при каждом запуске JVM. Поэтому порядок обхода меняется от прогона к прогону даже для
одинаковых аргументов:

```java
Map.of("a", 1, "b", 2).keySet().forEach(System.out::println); // a, b или b, a
```

`List.of` и `Stream.toList` этим не страдают — они индексируемые, поэтому аннотация их не трогает.

`HashMap`/`HashSet` тоже дают непредсказуемый порядок для ключей с identity-hash, а порядок
`Collectors.toSet`/`toMap`/`groupingBy` зависит от внутренней таблицы.

Если XML-снапшоты или `<diff>` содержат такие коллекции, тесты начинают «плавать».

## Быстрый старт

```java
@DeterministicCollections("com.example.myapp")
@SpringBootTest
public class MyIntegrationTest {
    // ...
}
```

`value()` — обязательный список префиксов fully qualified имён классов/пакетов. Инструментируются
только классы, чьё имя начинается с одного из префиксов. Аннотация сама помечена
`@IntegrationTesting`, поэтому отдельная `@IntegrationTesting` на классе не нужна.

## Что заменяется

| JDK API                                        | Результат                        |
|------------------------------------------------|----------------------------------|
| `Map.of(...)`, `Map.ofEntries(...)`            | неизменяемая `LinkedHashMap`     |
| `Map.copyOf(map)`                              | неизменяемая упорядоченная копия |
| `Set.of(...)` (включая varargs)                | неизменяемая `LinkedHashSet`     |
| `Set.copyOf(collection)`                       | неизменяемая упорядоченная копия |
| `Collectors.toSet()`                           | `LinkedHashSet`                  |
| `Collectors.toUnmodifiableSet()`               | неизменяемая `LinkedHashSet`     |
| `Collectors.toMap(k, v[, merge])`              | `LinkedHashMap`                  |
| `Collectors.toUnmodifiableMap(...)`            | неизменяемая `LinkedHashMap`     |
| `Collectors.groupingBy(...)` (1 и 2 аргумента) | `LinkedHashMap`                  |
| `new HashMap(...)`                             | `new LinkedHashMap(...)`         |
| `new HashSet(...)`                             | `new LinkedHashSet(...)`         |

## Что сохраняется

Меняется **только порядок итерации**. Контракт JDK остаётся прежним:

- `Map.of`, `Set.of`, `copyOf`, `toUnmodifiable*` остаются **неизменяемыми**;
- `toSet`, `toMap`, `groupingBy`, `new HashMap`, `new HashSet` остаются **мутабельными**;
- `null` в `Map.of`/`Set.of`/`copyOf` по-прежнему приводит к `NullPointerException`;
- дубликаты ключей/элементов по-прежнему приводят к `IllegalArgumentException`;
- `Collectors.toMap` без merge-функции по-прежнему кидает `IllegalStateException` на дубликат.

Это важно: если тест разрешит `map.put(...)` там, где в проде `Map.of` кинет
`UnsupportedOperationException`, тест начнёт пропускать реальные ошибки.

## Отключение групп

По умолчанию включены все замены. Если нужно временно отключить группу (например, для диагностики
или из-за проблем с переписыванием конструкторов), используйте `disabled`:

```java
@DeterministicCollections(
        value = "com.example.myapp",
        disabled = DeterministicCollections.Feature.HASH_COLLECTIONS)
```

Доступные группы:

| Группа             | Что отключает                                                            |
|--------------------|--------------------------------------------------------------------------|
| `MAP_OF`           | `Map.of` и `Map.ofEntries`                                               |
| `COPY_OF`          | `Map.copyOf` и `Set.copyOf`                                              |
| `SET_OF`           | `Set.of`                                                                 |
| `COLLECTORS`       | `toSet`, `toUnmodifiableSet`, `toMap`, `toUnmodifiableMap`, `groupingBy` |
| `HASH_COLLECTIONS` | `new HashMap` и `new HashSet`                                            |

Отключение `MAP_OF`, `SET_OF`, `COPY_OF` или `COLLECTORS` возвращает недетерминированный порядок —
используйте это только для диагностики. Основной практический сценарий — отключить
`HASH_COLLECTIONS`, если переписывание конструкторов конфликтует с конкретной библиотекой.

## Повторная инструментация

Агент устанавливается до создания Spring-контекста, поэтому бины загружаются уже
инструментированными. Если другой инструмент позже перезагружает классы, добавьте
`@RepeatInstrumentation` с тем же префиксом.

## Ограничения

- `Map::ofEntries` и аналогичные method references компилируются в `invokedynamic` и не
  перехватываются. То же касается `HashMap::new` и `HashSet::new`.
- `Collectors.toMap` с четырьмя аргументами (своя `mapFactory`) и `Collectors.groupingBy` с тремя
  аргументами (своя `mapFactory`) не заменяются: фабрику задаёте вы сами.
- Анонимные подклассы `new HashMap<>() {{ ... }}` остаются подклассами `HashMap`:
  `NEW` создаёт анонимный класс, а его `super()`-вызов не переписывается.
- `ConcurrentHashMap`, `Hashtable`, `WeakHashMap`, `IdentityHashMap` не трогаются: смена
  реализации сломала бы их семантику.
- `TreeMap`, `TreeSet`, `EnumMap`, `EnumSet`, `LinkedHashMap`, `LinkedHashSet` уже
  детерминированы и не требуют замены.
- Порядок обхода `ConcurrentHashMap` остаётся недетерминированным; при необходимости
  сортируйте данные перед сериализацией.

## Рекомендации

1. Указывайте в `value()` только пакеты приложения, а не весь classpath: инструментация
   сканирует тела методов всех подходящих классов.
2. Не отключайте `MAP_OF`/`SET_OF`/`COPY_OF`/`COLLECTORS` надолго — это возвращает проблему,
   ради которой аннотация и создавалась.
3. Проверяйте не только порядок, но и контракт: неизменяемость и реакции на `null`/дубликаты
   остаются JDK-шными.
