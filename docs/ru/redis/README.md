Интеграционное тестирование Redis
==================================

[English version](../../en/redis/README.md)

Этот модуль позволяет тестировать работу вашего приложения с базой данных Redis. Вы можете описывать
сценарии тестов в XML-файлах: записывать начальные данные в Redis перед тестом, вызывать методы
приложения и проверять, как изменились данные в базе после этого.

Фреймворк открывает собственное соединение с Redis (RESP2, Redis 5+) и не использует
`RedisConnectionFactory` приложения, поэтому драйвер SUT — Jedis, Lettuce, Redisson или
самописный — не важен. Spring Data Redis в classpath не требуется.

Как это работает?
-----------------

Вам не нужно вручную писать проверки кода (ассерты) на Java. Фреймворк делает всё автоматически:

1. **Подготовка данных:** Перед началом теста фреймворк записывает в реальный Redis те данные, которые
   вы указали в блоке `<init>`.
2. **Выполнение теста:** Запускается ваш тест (например, вызывается метод сервиса или отправляется
   сообщение в очередь).
3. **Слежение за базой:** Специальный фоновый механизм фреймворка мгновенно подхватывает любые изменения,
   которые ваше приложение делает в Redis (создание, изменение, удаление ключей или изменение их времени
   жизни TTL).
4. **Проверка результатов:** В конце теста фреймворк сравнивает снимок in-memory mirror, который
   обновляется репликацией Redis, с тем, что вы описали в блоке `<diff>`, и показывает разницу в виде
   удобного визуального сравнения (Diff), если что-то пошло не так.

Подключение к проекту
---------------------

Чтобы тесты с Redis начали работать, достаточно добавить одну аннотацию над вашим тестовым классом в Java:

```java
package com.example.redis;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.redis.EnableTestRedis;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.stream.Stream;

@EnableTestRedis // <-- Эта аннотация включает поддержку тестов Redis
@SpringBootTest
public class UserRedisIntegrationTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> redisTests() throws Exception {
        // Указываем путь к нашему XML-файлу с тестами
        return dynamicTestBuilder.build("tests/redis-user.xml");
    }
}
```

Контейнер для тестов
--------------------

`@EnableTestRedis` также активирует контейнер Redis, объявленный в `application.yml` (или
`application-<profile>.yml`):

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
```

По умолчанию используется образ `redis:8.0.2-alpine` и порт `6379`; настройки контейнера
описаны в [Configuration](Configuration.md). Если приложение работает с тем же Redis, укажите
ему опубликованные свойства:

```yaml
spring:
  data:
    redis:
      host: ${integration.testing.redis.connections.redissonConnectionFactory.host}
      port: ${integration.testing.redis.connections.redissonConnectionFactory.port}
      password: ${integration.testing.redis.connections.redissonConnectionFactory.password}
```

Для внешнего Redis задайте `host` в подключении или отключите контейнер через
`container.enabled: false`.

Быстрый старт: Пишем первый тест
---------------------------------

Создайте файл `src/test/resources/tests/redis-user.xml`. В этом примере мы:

* Очистим базу данных перед тестом.
* Запишем сессию пользователя со значением `ACTIVE`.
* Проверим, что ключ действительно появился в базе.
* Вызовем метод удаления и убедимся, что ключ пропал из Redis.

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- @formatter:off -->
<test type="Container">
    <!-- Очищаем базу данных Redis перед запуском теста -->
    <init type="KeyValueStorageInit" name="redissonConnectionFactory" clear="true" />

    <test type="Case" name="Тестирование сессий в Redis">
        
        <test type="Part" name="Шаг 1: Создание сессии">
            <!-- Вызываем метод set у бина redisStringFacade -->
            <bean>redisStringFacade</bean>
            <method>set</method>
            <arg>user:session:100</arg>
            <arg>ACTIVE</arg>
            
            <!-- Проверяем, что в Redis добавился наш ключ -->
            <diff storage="redissonConnectionFactory">
                <insert key="user:session:100">ACTIVE</insert>
            </diff>
        </test>

        <test type="Part" name="Шаг 2: Проверка чтения сессии">
            <bean>redisStringFacade</bean>
            <method>get</method>
            <arg>user:session:100</arg>
            <!-- Метод должен вернуть ACTIVE -->
            <result>ACTIVE</result>
        </test>

        <test type="Part" name="Шаг 3: Удаление сессии">
            <bean>redisStringFacade</bean>
            <method>delete</method>
            <arg>user:session:100</arg>
            <!-- Метод удаления вернул true (успешно) -->
            <result type="Boolean">true</result>
            
            <!-- Проверяем, что ключ действительно удалился из Redis -->
            <diff storage="redissonConnectionFactory">
                <delete key="user:session:100"/>
            </diff>
        </test>
        
    </test>
</test>
```

Push-сообщения Pub/Sub
-----------------------

Модуль также перехватывает push-сообщения Redis Pub/Sub (`PUBLISH`/`SPUBLISH`): их можно
проверять в `<outboundMessage>` и отправлять из теста через `<inboundMessage>`. Каналы
матчатся теми же `schemas`, что и ключи; подробности — в [Push-сообщениях](Push-Messages.md).

Поддерживаемые типы данных Redis
---------------------------------

Вы можете работать со всеми основными типами данных Redis. Вот как они записываются в XML:

| Тип Redis                                       | Описание                                                                                                      |
|-------------------------------------------------|---------------------------------------------------------------------------------------------------------------|
| **String** (Строки)                             | Обычный текст                                                                                                 |
| **Hash** (Хэши / Словари)                       | Набор полей и значений (как папки с файлами). Каждое поле может иметь своё время жизни (TTL)                  |
| **List** (Списки)                               | Список элементов, в котором важен порядок добавления                                                          |
| **Set** (Множества)                             | Набор уникальных элементов (без дубликатов)                                                                   |
| **Sorted Set** (ZSet / Упорядоченные множества) | Элементы, у каждого из которых есть числовой балл (score), по которому они автоматически сортируются          |
| **Stream** (Стримы)                             | Очередь сообщений, где у каждого сообщения есть свой ID (например, `1698400000000-0`) и набор полей           |
| **HyperLogLog** (HLL)                           | Структура для быстрого подсчёта уникальных элементов (в тестах отображается как обычное уникальное множество) |

---
[← На главную](../README.md)
