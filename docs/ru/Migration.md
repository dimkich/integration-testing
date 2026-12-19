# Миграция на версию 0.4.0

Версия 0.4.0 удаляет поддержку Spring Cloud bootstrap. Контейнеры теперь запускаются
probe-ом до старта Spring по обычной локальной конфигурации.

## Что удалено

* Зависимость `spring-cloud-starter-bootstrap` и Spring Cloud BOM.
* Чтение `bootstrap.yml`, `bootstrap-<profile>.yml` и `bootstrap-test.yml`.
* Bootstrap-конфигурации модулей (`*ContainerBootstrapConfig`).
* Второй Spring-контекст, который создавался для bootstrap.
* Атрибут `@MockJavaTime#dockerImages`: libfaketime теперь включается у конкретного контейнера.
* Инициализация `StubInit` (и её прежнее имя `mockInit`): не нужна, потому что счётчики результатов и ответов стабов
  сбрасываются автоматически в начале каждого `Case`.

## Что перенести

Перенесите объявления контейнеров из `bootstrap*.yml` в обычную локальную конфигурацию:

* `bootstrap.yml` → `application.yml`;
* `bootstrap-<profile>.yml` → `application-<profile>.yml`;
* `bootstrap-test.yml` → `application-test.yml`.

Содержимое блоков `integration.testing.<module>.connections.*` не меняется. Например, было:

```yaml
# bootstrap-test.yml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

Стало:

```yaml
# application-test.yml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

Аннотации `@EnableTestPostgreSQL`, `@EnableTestRedis`, `@EnableTestKafka` и `@EnableTestS3`
продолжают включать контейнеры. Без аннотации контейнеры не запускаются.

### Время в контейнерах

Атрибут `@MockJavaTime(dockerImages = ...)` удалён. Включите libfaketime у конкретного
контейнера:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          container:
            faketime: true
```

Флаг несовместим с `reuse-container`: переиспользованный контейнер не может разделять IPC
с новым `libfaketime-server`.

### Инициализация key-value хранилищ

Атрибут `clear` у `KeyValueStorageInit` удалён. Объявление инициализатора теперь описывает полное
содержимое хранилища, как `S3StorageInit` и `SqlStorageInit`:

* контейнер или `Case` — удаляются записи, отсутствующие в объявлении, и загружается объявленный `map`;
* `Part` — добавляются только новые или изменённые записи части;
* пустое объявление `<init type="KeyValueStorageInit" name="..."/>` объявляет хранилище пустым.

Уберите `clear="true"` из тестовых XML: поведение не изменится. Прежний режим `clear="false"`
(загрузить данные без очистки) удалён: на границе кейса хранилище всегда приводится к
объявленному состоянию.

### Сброс стабов

Удалите из тестовых XML `<init type="StubInit" .../>` и `<init type="mockInit" .../>`: счётчики
результатов `StubCall` и ответов `WebStubCall` теперь сбрасываются автоматически в начале каждого
`Case`. Внутри одного `Case` все `Part` продолжают общую последовательность. Если несколько
соседних `Case` намеренно расходовали одну последовательность результатов, объедините их в один
`Case` с `Part`.

## Где можно объявлять контейнеры

Probe читает только локальную часть конфигурации:

* `application*.yml`, `application*.properties` и профильные файлы;
* локальные `spring.config.import` (`classpath:`, `file:`, `configtree:`);
* `@SpringBootTest(properties)`, `@TestPropertySource`, `@ActiveProfiles`;
* системные свойства и переменные окружения.

Удалённые источники (Vault, Config Server, Consul) на probe не читаются: их локации считаются
пустыми, сетевых вызовов нет. Поэтому объявления контейнеров должны быть доступны локально.
Если после полного разрешения конфигурации спецификация контейнера изменилась, приложение
падает с понятной ошибкой, а не работает с чужим контейнером.

Не поддерживаются как источник объявлений контейнеров:

* `@PropertySource` и `@DynamicPropertySource` на конфигурациях приложения;
* `PropertySourceLocator` и property sources, добавленные кодом;
* environment post-processors, которым нужен контейнер;
* собственный Spring Cloud bootstrap в приложении под тестом.

## Жизненный цикл

Контейнеры запускаются один раз на спецификацию и переиспользуются контекстами. Контейнер
останавливается, когда закрывается последний использующий его контекст. Если тест не создал
контекст, контейнер останавливается после тестового класса. При завершении JUnit-сессии
останавливаются все оставшиеся контейнеры.

## Параллельный запуск

Независимые контейнеры одного тестового класса запускаются параллельно на общем тестовом пуле.
Probe сначала связывает подключения, затем стартует все контейнеры, чьи объявления уже
разрешены. Если подключение ссылается на endpoint другого контейнера, оно стартует после
публикации этого endpoint-а. Пул живёт до конца JUnit-сессии и переиспользуется следующими
тестовыми классами.

## Если что-то не работает

* `Connection '...' is not visible in the local configuration used by the probe` — объявление
  контейнера пришло из удалённого источника или из источника, который probe не читает.
  Перенесите его в `application*.yml`.
* `container specification changed after the probe` — полная конфигурация изменила параметры
  контейнера. Оставьте параметры контейнера в локальной конфигурации.
* Контейнер не стартует — проверьте, что тест помечен аннотацией модуля и что нужный профиль
  активен через `@ActiveProfiles`.
