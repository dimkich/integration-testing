Интеграционное тестирование PostgreSQL
=======================================

[English version](../../en/postgresql/README.md)

Модуль позволяет тестировать приложение, которое работает с PostgreSQL, не описывая проверки вручную.
Вы готовите данные перед тестом, вызываете код приложения и указываете в XML, какие изменения должны
произойти в базе. Фреймворк сам читает изменения, строит diff и восстанавливает состояние между тестами.

Модуль рассчитан на сценарии, где приложение и тест работают с одной и той же базой. Отдельный
`DataSource` приложения при этом не обязателен: фреймворк открывает собственное JDBC-подключение по
параметрам из конфигурации.

## Что умеет модуль

* Подготавливать схему и данные через SQL-файлы, inline SQL и DBUnit-датасеты.
* Автоматически показывать изменения строк в формате `<diff>`.
* Сравнивать состояние до и после теста, а не писать assertion для каждой колонки.
* Поддерживать PostgreSQL-типы: массивы, `json`/`jsonb`, `hstore`, `bytea`, составные типы, время,
  identity- и generated-колонки.
* Настраивать serde для отдельных колонок и исключать технические поля из diff.
* Возвращать базу к нужному состоянию перед следующим тестом без полной перезагрузки всех данных,
  когда это возможно.

## Как это работает

1. **Подготовка.** `SqlStorageSetup` создаёт схему, выполняет SQL-запросы и регистрирует
   DBUnit-датасеты; `SqlStorageInit` очищает и загружает нужные таблицы из датасета и выполняет SQL.
2. **Выполнение.** Тест вызывает метод вашего приложения или отправляет сообщение. Изменения,
   которые приложение делает в PostgreSQL, попадают в технический журнал.
3. **Проверка.** После теста фреймворк читает журнал и сравнивает начальное и конечное состояние
   строк. Результат сравнения показывается в `<diff>`.
4. **Переход к следующему тесту.** Следующий `init` возвращает базу к своему состоянию. Если откат
   строк дешевле перезагрузки таблицы, фреймворк откатывает изменения; иначе заново загружает таблицу
   из DBUnit-датасета (а таблицу, объявленную пустой, очищает).
5. **Завершение файла тестов.** Применяется default-состояние хранилища: таблицы, оставшиеся
   загруженными после последнего теста, очищаются, а изменения SUT откатываются или сбрасываются.

## Подключение

Добавьте зависимость модуля:

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing.postgresql</groupId>
    <artifactId>integration-testing-postgresql</artifactId>
</dependency>
```

Включите поддержку PostgreSQL одной аннотацией над тестовым классом:

```java
package com.example.postgres;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.postgresql.EnableTestPostgreSQL;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestPostgreSQL
@SpringBootTest
@ActiveProfiles("test")
public class UserPostgresTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("tests/postgres-user.xml");
    }
}
```

`@EnableTestPostgreSQL` активирует контейнеры PostgreSQL, объявленные в `application.yml` (или
`application-<profile>.yml`). Контейнеры поднимаются только у тестов с этой аннотацией. Для внешней
базы задайте `host` в подключении; подробности — в разделе [Конфигурация](Configuration.md).

## Быстрый старт

### Конфигурация подключения

Имя `dataSource` в примере — это имя подключения фреймворка. Оно не обязано совпадать с именем
бина `DataSource` в приложении, но должно совпадать с `name` в `<init>` и с атрибутом `storage`
в `<diff>`.

Контейнер объявляется в `application-test.yml`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

Подключение можно дополнить в том же файле; `defaultSchema` по умолчанию — `public`, остальные
параметры — в разделе [Конфигурация](Configuration.md).

Форма `<diff>` не настраивается: она строится по общим правилам
(см. [Данные и diff](Data-and-Diff.md)).

### Файл тестов

```xml
<?xml version="1.0" encoding="UTF-8"?>
<test type="Container" name="Users">
    <!-- Схема и DBUnit-датасет регистрируются один раз на контейнер. -->
    <init type="SqlStorageSetup" name="dataSource">
        <sqlFilePath>schema.sql</sqlFilePath>
        <dbUnitPath>db-data.xml</dbUnitPath>
    </init>

    <test type="Case" name="Create user">
        <!-- Загружаем таблицу users из db-data.xml. -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToLoad>users</tablesToLoad>
        </init>

        <bean>userService</bean>
        <method>create</method>
        <arg type="Long">100</arg>
        <arg>Ivan</arg>
        <arg>ivan@example.com</arg>

        <diff storage="dataSource">
            <insert key="users/100">
                <id type="Integer">100</id>
                <name>Ivan</name>
                <email>ivan@example.com</email>
            </insert>
        </diff>
    </test>
</test>
```

Формат `<diff>` и правила формирования ключей описаны в разделе
[Данные и diff](Data-and-Diff.md).

## Требования

* JDK 17 и Spring Boot 3.0–4.2.
* PostgreSQL. Для контейнерного режима нужен запущенный Docker.
* Техническая учётная запись должна уметь создавать служебную таблицу журнала, функции и триггеры,
  а также выполнять `ALTER SEQUENCE` и `SET session_replication_role`. Подробности — в разделе
  [Конфигурация](Configuration.md#требования-к-окружению).
* Для колонок `hstore` должно быть установлено расширение `hstore`.
* Для `bytea` ожидается стандартный `bytea_output = 'hex'`.

## Дальше

* [Конфигурация](Configuration.md) — подключения, права, `columns`, `ignore` и `excludedFields`.
* [Данные и diff](Data-and-Diff.md) — `SqlStorageSetup`, `SqlStorageInit`, DBUnit и `<diff>`.
* [Типы и serde](Types-and-Serde.md) — как PostgreSQL-типы выглядят в XML и как настроить свои.
* [Устранение неполадок](Troubleshooting.md) — пустой diff, ошибки прав, конвертации и схемы.

---
[← На главную](../README.md)
