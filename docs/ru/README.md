# Документация Integration Testing Framework

[English Version](../en/README.md)

Фреймворк для глубокого интеграционного тестирования Spring Boot приложений, позволяющий декларативно описывать сценарии
в XML и полностью контролировать окружение (БД, Время, Асинхронность).

## Основные возможности

* **Декларативность**: Описание тестов во внешних файлах без перекомпиляции кода.
* **Управление состоянием**: Автоматическое отслеживание «грязных» таблиц БД и интеллектуальная очистка.
* **Синхронизация асинхронности**: 5 стратегий ожидания завершения фоновых задач (Wait-Completion).
* **Манипуляция временем**: Подмена Java Time API во всей JVM через `@MockJavaTime`; `System.currentTimeMillis()` — в указанных пакетах.
* **Продвинутые стабы**: Поддержка статических методов, конструкторов и запись реальных вызовов.

## Разделы документации

### Основы

* **[Миграция на 0.4.0](Migration.md)** — Перенос контейнеров из `bootstrap*.yml`, отказ от Spring Cloud.
* **[Быстрый старт](Quick-Start.md)** — Запуск первого теста за 5 минут.
* **[Иерархия тестов](Test-Hierarchy.md)** — Структура Container, Case, Part и правила выполнения (bean/method или
  inboundMessage).
* **[Конфигурация TestSetupModule](TestSetupModule.md)** — Регистрация типов, алиасов и настройка клонирования.
* **[Инициализация тестов](Initialization.md)** — Настройка окружения: время, БД, кэши, стабы.
* **[Изменения хранилищ](Storage-Diff.md)** — `<diff>`, операции, ключи и обновление эталонов.

### Serde

* **[Обзор Serde](serde/README.md)** — Выбор источника, `target-class`/`object-mapper-ref`, провайдеры ядра,
  наследование настроек, диагностика.
* **[Бинарные упаковки](serde/Binary-Envelopes.md)** — Envelope-структура,
  теги `{CONTENT}`, `{LEN}`, `{VER}`, `{TS}`, `{CRC32}`, `{FIX}`, `{STR}`, примеры для Redis,
  Kafka.
* **[Расширяемость Serde](serde/Extensibility.md)** — Свои форматы (`TestSerdeProviderFactory`), фабрики
  конвертеров (`TestSerdeConverterFactory`),
  адаптеры (`TestSerdeAdapter`), декораторы (`TestSerdeDecoratorFactory`), теги `BinarySegment`.

### Redis

* **[Обзор Redis](redis/README.md)** — Настройка `@EnableTestRedis`, XML-примеры, типы данных.
* **[Типы данных](redis/Data-Types.md)** — Инициализация, `<diff>`, XML-шаблоны для Hash, List, Set, ZSet,
  Stream, HyperLogLog.
* **[Конфигурация](redis/Configuration.md)** — Подключения, Deep Merge, Longest-Prefix Match,
  полный `application-test.yml`.
* **[Push-сообщения](redis/Push-Messages.md)** — Перехват `PUBLISH`/`SPUBLISH`,
  `<inboundMessage>`/`<outboundMessage>`, схемы каналов, дедупликация.
* **[TTL и Time Shift](redis/TTL-Time-Shift.md)** — Виртуальное время, TTL хэш-полей (Redis 7.4+), пошаговый сценарий.
* **[Устранение неполадок](redis/Troubleshooting.md)** — `Method not found`, `No handler`, `Redis Sync Timeout`,
  пустой `<diff>`.
* **[Расширяемость](redis/Extensibility.md)** — Кастомные кодек/схема/доступ к данным, обработчики
  потоков и событий, `TestSetupModule.addSubTypes()`.

### PostgreSQL

* **[Обзор PostgreSQL](postgresql/README.md)** — Настройка `@EnableTestPostgreSQL`, быстрый старт,
  подготовка данных и автоматический diff.
* **[Конфигурация](postgresql/Configuration.md)** — Подключения, права, `columns`, `ignore`,
  `excludedFields` и форма diff.
* **[Данные и diff](postgresql/Data-and-Diff.md)** — `SqlStorageSetup`, `SqlStorageInit`,
  DBUnit-датасеты, `<diff>` и ключи строк.
* **[Типы и serde](postgresql/Types-and-Serde.md)** — PostgreSQL-типы в XML, массивы, JSON,
  composite, `hstore`, `bytea` и свои конвертеры.
* **[Устранение неполадок](postgresql/Troubleshooting.md)** — Пустой diff, ошибки прав, схемы,
  конвертации и Testcontainers.

### S3

* **[Обзор S3](s3/README.md)** — Настройка `@EnableTestS3`, MinIO/Testcontainers, быстрый старт
  и форматы содержимого.
* **[Конфигурация](s3/Configuration.md)** — Подключения, контейнеры и пресеты, бакеты, маски
  ключей и наследование serde.
* **[Данные и diff](s3/Data-and-Diff.md)** — `S3StorageInit`, объекты и бакеты, `<diff>` и
  жизненный цикл данных.
* **[Serde и content types](s3/Serde-and-Content-Types.md)** — Определение формата по Content-Type
  и расширению, charset, `binary-envelope`.
* **[Расширяемость](s3/Extensibility.md)** — Свои `SerdeCodec`, провайдеры и адаптеры,
  `TestSetupModule`.
* **[Устранение неполадок](s3/Troubleshooting.md)** — Docker, бакеты, пустой diff, charset и
  prefetch.

### ZooKeeper

* **[Обзор ZooKeeper](zookeeper/README.md)** — Настройка `@EnableTestZookeeper`, контейнер,
  декларативная инициализация и ephemeral-узлы.
* **[Конфигурация](zookeeper/Configuration.md)** — Подключения, контейнер, `root-path`,
  схемы путей и публикуемые свойства.
* **[Данные и diff](zookeeper/Data-and-Diff.md)** — `ZookeeperNode`, полное и аддитивное
  применение, diff, serde, watch и lease-сценарии.

### Kafka

* **[Обзор Kafka](kafka/README.md)** — Настройка `@EnableTestKafka`, XML-примеры, отправка и проверка сообщений.
* **[Конфигурация](kafka/Configuration.md)** — Подключения, топики и regex-маски, настройки serde,
  `ignore`/`ignore-inbound`, `excluded-fields`.
* **[Записи и заголовки](kafka/Records-and-Headers.md)** — `<inboundMessage>`/`<outboundMessage>`, заголовки,
  tombstone, ошибки десериализации.
* **[Serde в Kafka](kafka/Serde.md)** — Настройка записи целиком и по частям,
  `spring-json`/`spring-xml`, заголовки с информацией о типе; общие правила — в [обзоре Serde](serde/README.md).
* **[In-Flight и лаг](kafka/In-Flight-and-Lag.md)** — Ожидание обработки, два режима, таймауты, Cold Start, транзакции.
* **[Устранение неполадок](kafka/Troubleshooting.md)** — Timeout ожидания, ошибки serde-конфига, пропавшие
  сообщения, Docker.
* **[Сценарии с ошибками](kafka/Error-Handling.md)** — Незакоммиченные позиции offset, пропущенные упавшие сообщения,
  принудительный коммит из теста.
* **[Расширяемость](kafka/Extensibility.md)** — Свои сериализаторы, десериализаторы и заголовки через
  `bean-ref`; свои форматы — в [расширяемости Serde](serde/Extensibility.md).

### Web

* **[Обзор Web](web/README.md)** — `@EnableTestWeb`, мок-серверы HTTP/SSE/WebSocket,
  клиенты к приложению, конфигурация и ожидание.

### Инструменты и Интеграция

* **[Интеграция с IntelliJ IDEA](IDEA-Plugin.md)** — Управление тестами через плагин, визуальный Diff и режим
  Live Coding.
* **[Стабы в тестах](Stubs.md)** — Использование `@StubBean`, `@StubConstruction` и `@StubStaticMethods`.
* **[Мокирование времени](MockJavaTime.md)** — Детерминированное время через `@MockJavaTime`.
* **[Детерминированные коллекции](Deterministic-Collections.md)** — Упорядоченные
  `Map.of`/`Set.of`/`HashMap`/`HashSet` и коллекторы через `@DeterministicCollections`.
* **[Одновременный запуск тестовых классов](Parallel-Run.md)** — Классы в одной JVM
  выполняются последовательно; параллельный запуск — только по отдельным JVM.

### Расширенные возможности

* **[DSL выражений](Expression-DSL.md)** — `pointcut`, `when`, `await`, `size`: синтаксис и справочник функций.
* **[Система Wait-Completion](wait-completion.md)** — Ожидание завершения асинхронных процессов.
* **[Расширение diff](Storage-Diff-Extensibility.md)** — Свои презентеры и рендереры для `<diff>`.
* **[Хуки на методы](Method-Hooks.md)** — `@OnMethodEnter`/`@OnMethodExit`: наблюдение и внедрение поведения в методы
  приложения.
* **[Хуки и преобразователи](Hooks-and-Converters.md)** — Использование `BeforeTest`, `AfterTest` и `TestConverter`.
* **[Аннотация JsonMapAsEntries](JsonMapAsEntries.md)** — Продвинутый маппинг коллекций для XML.
* **[Механизм ResettableIterator](ResettableIterator.md)** — Многоразовые итераторы для тестов.

---
[← На главную](../../README.md)