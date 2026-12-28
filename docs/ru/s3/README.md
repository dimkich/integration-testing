Интеграционное тестирование S3
==============================

[English version](../../en/s3/README.md)

Этот модуль позволяет тестировать приложение, которое работает с S3-совместимым объектным
хранилищем. Сценарии описываются в XML: перед тестом вы объявляете бакеты и объекты, затем
вызываете код приложения и проверяете, какие объекты появились, изменились или исчезли.

Фреймворк открывает собственное соединение с S3 и не использует клиент приложения
(`S3Client`, `MinioClient` или самописную обёртку). Поэтому библиотека, которой работает SUT,
не важна. Встроенный MinIO поднимается через Testcontainers, но модуль работает и с внешним
S3-совместимым endpoint.

Как это работает?
-----------------

1. **Подготовка данных.** Перед тестом применяется декларация `<init type="S3StorageInit">`:
   создаются объявленные бакеты, загружаются объявленные объекты, а лишние объекты управляемых
   бакетов удаляются (в режиме автообнаружения — и лишние бакеты).
2. **Выполнение теста.** Запускается ваш сценарий: вызывается метод сервиса, отправляется запрос
   или сообщение.
3. **Чтение состояния.** После теста фреймворк рекурсивно перечисляет объекты управляемых
   бакетов. Размер и ETag показывают, какие объекты изменились; тела неизменившихся объектов
   повторно не скачиваются. Для изменившихся объектов читается тело и Content-Type.
4. **Проверка результатов.** Тело десериализуется по правилам модуля (JSON, XML, YAML, строка или
   байты) и сравнивается с блоком `<diff>`. Существование бакетов также входит в проверку.
5. **Переход к следующему тесту.** Следующий `init` восстанавливает своё объявленное состояние,
   поэтому изменения SUT не протекают в соседние кейсы.

Состояние S3 фреймворк определяет рекурсивным листингом, а не по событиям. Уведомления MinIO
использует только фоновый prefetch, и это лишь оптимизация: без него diff работает так же.

Подключение к проекту
---------------------

Добавьте зависимость модуля:

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing.s3</groupId>
    <artifactId>integration-testing-s3</artifactId>
</dependency>
```

Включите поддержку S3 одной аннотацией над тестовым классом:

```java
package com.example.s3;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.s3.EnableTestS3;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestS3
@SpringBootTest
@ActiveProfiles("test")
public class DocumentS3IntegrationTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> s3Tests() {
        return dynamicTestBuilder.build("tests/s3-documents.xml");
    }
}
```

Настройки S3 читаются при probe до старта Spring из локальной конфигурации (`application*.yml`,
локальные `spring.config.import`, тестовые properties). Контейнеры поднимаются только у тестов с
`@EnableTestS3`; одной конфигурации без аннотации недостаточно:

```yaml
integration:
  testing:
    s3:
      connections:
        s3:
          container:
            type: minio
          access-key: testAccessKey
          secret-key: testSecretKey
          buckets:
            - documents
          default-bucket: documents
```

Для встроенного контейнера нужен Docker. Для внешнего endpoint Docker не требуется; подключение
описывается через `host` и credentials — см. [Конфигурацию](Configuration.md).

Быстрый старт: первый тест
--------------------------

Создайте файл `src/test/resources/tests/s3-documents.xml`. В примере мы:

* объявляем бакет `documents` с одним JSON-объектом;
* вызываем метод приложения, который меняет статус заказа;
* проверяем, что в S3 изменился только статус объекта.

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- @formatter:off -->
<test type="Container" name="Documents">
    <init type="S3StorageInit" name="s3">
        <bucket name="documents">
            <object key="orders/order-1.json">
                <content contentType="application/json" type="LinkedHashMap">
                    <id>order-1</id>
                    <customer>Anton</customer>
                    <status>NEW</status>
                </content>
            </object>
        </bucket>
    </init>

    <test type="Case" name="Order is processed">
        <bean>orderService</bean>
        <method>process</method>
        <arg>order-1</arg>

        <diff storage="s3">
            <update key="documents/orders/order-1.json" type="LinkedHashMap"
                    contentType="application/json">
                <status>DONE</status>
            </update>
        </diff>
    </test>
</test>
```

`storage` в `<diff>` и `name` в `<init>` — это имя подключения из
`integration.testing.s3.connections`. У `<init>` это имя по умолчанию `s3`.

Поддерживаемые форматы содержимого
---------------------------------

| Формат   | Как выглядит в тесте                                  |
|----------|-------------------------------------------------------|
| `string` | Обычный текст; также для `text/*` и неизвестных типов |
| `json`   | Структура JSON; в `<diff>` сравнивается по полям      |
| `xml`    | Структура XML; в `<diff>` сравнивается по элементам   |
| `yaml`   | Структура YAML; в `<diff>` сравнивается по полям      |
| `bytes`  | Сырые байты; в XML пишутся в Base64 с `type="byte[]"` |

Формат `yaml` доступен, когда на classpath есть `jackson-dataformat-yaml`.

Если в конфигурации не задан явный источник, формат выбирается по Content-Type и расширению
ключа. Порядок выбора и работа с charset описаны в
[Serde и content types](Serde-and-Content-Types.md).

Дальше
------

* **[Конфигурация](Configuration.md)** — подключения, контейнеры, бакеты, маски ключей и
  наследование serde.
* **[Данные и diff](Data-and-Diff.md)** — `S3StorageInit`, объекты, бакеты, `<diff>` и
  жизненный цикл данных.
* **[Serde и content types](Serde-and-Content-Types.md)** — определение формата, charset,
  `target-class`, `object-mapper-ref` и `binary-envelope`.
* **[Расширяемость](Extensibility.md)** — свои `SerdeCodec`, провайдеры и адаптеры.
* **[Устранение неполадок](Troubleshooting.md)** — Docker, бакеты, пустой diff, charset и
  prefetch.

---
[← На главную](../README.md)
