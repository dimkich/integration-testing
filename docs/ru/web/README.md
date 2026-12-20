# Web-модуль

Модуль поднимает встроенные HTTP-серверы для тестов. Через них можно проверить приложение
по реальному сетевому контуру: HTTP-запросы, Server-Sent Events и WebSocket.

## Подключение

```xml
<dependency>
    <groupId>io.github.dimkich.integration.testing.web</groupId>
    <artifactId>integration-testing-web</artifactId>
    <scope>test</scope>
</dependency>
```

Модуль работает на Spring Boot 3.0–4.2. На Boot 4 для `@AutoConfigureMockMvc` нужен
`spring-boot-starter-webmvc-test`: аннотация и `MockMvcBuilderCustomizer` переехали в пакет
`org.springframework.boot.webmvc.test.autoconfigure`. `RestTemplateCustomizer` на Boot 4
находится в `org.springframework.boot.restclient` (артефакт `spring-boot-restclient`),
а `spring-boot-starter-web` заменён на `spring-boot-starter-webmvc`.

На тестовом классе:

```java
@EnableTestWeb
@SpringBootTest
public class MyWebTest {
    @Autowired
    DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("my-web-test.xml");
    }
}
```

`@EnableTestWeb` дожидается работы мок-серверов и клиентских соединений перед проверками и
публикует в окружение фактические адреса серверов:

```text
integration.testing.web.servers.<server>.port
integration.testing.web.servers.<server>.url
```

Поэтому приложение может ссылаться на адрес через placeholder:

```yaml
external:
  billing-service:
    base-url: "${integration.testing.web.servers.billingGateway.url}"
```

## Клиенты к тестируемому приложению

`@EnableTestWeb` может зарегистрировать клиентов, которые вызывают тестируемое приложение:

```java
@EnableTestWeb(
        openApis = {
                @EnableTestWeb.OpenApi(
                        apiClass = MarketDataApi.class,
                        beanName = "marketData",
                        basePath = "http://localhost:${local.server.port}/api/v2",
                        errorResponseClass = ApiErrorDto.class)
        },
        restTemplates = @EnableTestWeb.RestTemplate(
                beanName = "mockRestTemplate",
                basePath = "http://localhost:${local.server.port}")
)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public class MyApiTest {
}
```

`openApis` настраивает клиент, сгенерированный из OpenAPI. Для каждого объявления создаются бин API
(`beanName`), его `ApiClient` и `RestTemplate`. Если `beanName` не задан, имя API-бина выводится из
имени класса (первая буква в нижнем регистре). Имена вспомогательных бинов —
`<beanName>_ApiClient` и `<beanName>_RestTemplate`. `basePath` передаётся в `ApiClient`,
`errorResponseClass` задаёт тип тела ошибки для методов, возвращающих `ResponseEntity`
(по умолчанию `SpringErrorDto`); остальные методы получают исключение. Через
`restTemplateBeanName` можно указать существующий `RestTemplate` вместо создания нового. Класс API
должен иметь конструктор с одним параметром `ApiClient`. Если `basePath` не задан, используется
адрес тестового приложения (`http://localhost:${local.server.port}` в embedded-окружении и
`http://localhost` в `MOCK`); сгенерированному `ApiClient` нужен абсолютный URL.

В `basePath` можно использовать плейсхолдеры, включая `${local.server.port}`: для OpenAPI значение
разрешается при создании клиента, для `RestTemplate` — при отправке запроса, то есть в обоих случаях
уже после старта встроенного сервера.

`restTemplates` создаёт обычный `RestTemplate` с указанным именем; по умолчанию бин называется
`testRestTemplate`. `basePath` используется для разрешения относительных URL; если он не задан,
относительные URL разрешаются от адреса тестового приложения (`http://localhost:${local.server.port}`
в embedded-окружении и `http://localhost` в `MOCK`).

К создаваемым `RestTemplate` применяются все бины `RestTemplateCustomizer` из тестового контекста —
через них можно добавить авторизацию, логирование и другие сквозные заголовки. На Boot 4 этот
интерфейс находится в `org.springframework.boot.restclient`. В embedded-окружении
поддерживаются все HTTP-методы, включая `PATCH`.

В окружении `MOCK` запросы клиентов идут через `MockMvc`, поэтому нужен `@AutoConfigureMockMvc`;
при этом поддерживается `multipart/form-data`. В `RANDOM_PORT` и `DEFINED_PORT` клиенты отправляют
реальные HTTP-запросы.

### Исключение полей из сравнения

Заголовки и поля тела, которые зависят от транспорта или текущего времени, исключаются настройкой
`excluded-fields`:

```yaml
integration:
  testing:
    web:
      excluded-fields:
        headers:
          - Date
          - Content-Length
        body:
          - generatedAt
```

Настройка применяется к HTTP-обмену:

- у HTTP-ответов тестовых клиентов (`TestHttpClient`, а также `RestTemplate` и OpenAPI-клиентов,
  созданных `@EnableTestWeb`) исключаются указанные заголовки и поля тела;
- у HTTP-мок-серверов исключённые заголовки и поля тела не участвуют в сопоставлении входящего
  запроса со стабом;
- SSE- и WebSocket-сообщения этой настройкой не фильтруются.

Имена заголовков сравниваются без учёта регистра, пути `body` — точечные пути полей. Порядок
заголовков в XML не зависит от транспорта, поэтому `MOCK` и реальный сервер дают одинаковый
результат. Для ответов с ошибочным статусом очищаются заголовки; тело исключения не фильтруется.

Настройки наследуются по уровням: `integration.testing.web` → сервер → endpoint → method.
Наборы объединяются, поэтому endpoint может только добавить исключения к глобальным:

```yaml
integration:
  testing:
    web:
      servers:
        default:
          http:
            - path: /api/orders
              excluded-fields:
                body: [revision]
              methods:
                PATCH:
                  excluded-fields:
                    body: [updatedAt]
```

Исключения на уровне endpoint-а и метода применяются к HTTP-мок-серверам; глобальные настройки
действуют на все web-клиенты и мок-серверы. Внешний `RestTemplate`, переданный через
`restTemplateBeanName`, настраивается самостоятельно.

### Клиенты к приложению: `@EnableTestWeb.HttpClient`

Для HTTP, SSE и WebSocket используется клиент к тестируемому приложению. Объявлений может быть
несколько — например, когда приложение слушает несколько портов:

```java
@EnableTestWeb(httpClients = {
        @EnableTestWeb.HttpClient,
        @EnableTestWeb.HttpClient(beanName = "admin",
                baseUrl = "http://localhost:${local.server.port}/admin/")
})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class MyTest {
}
```

Каждое объявление создаёт бин `TestHttpClient` с именем из `beanName`; по умолчанию —
`testHttpClient`. Два объявления с одинаковым именем считаются ошибкой. У каждого клиента свой
`baseUrl` и свой набор cookie, поэтому сессии разных клиентов не смешиваются. Без объявленных
`httpClients` бин `testHttpClient` существует, но отключён: HTTP-вызовы и `SseConnect` /
`WebSocketConnect` завершаются ошибкой с подсказкой объявить клиента. Для работы только с
мок-серверами клиенты не нужны.

Каждый бин `TestHttpClient` повторяет `RestTemplate.exchange`: запрос описывается `RequestEntity`
или `HttpEntity`, ответ приходит как `ResponseEntity`. `Multipart/form-data` и
`application/x-www-form-urlencoded` собираются Spring-конвертерами: вручную boundary и кодирование
писать не нужно.

`baseUrl` по умолчанию — `http://localhost:${local.server.port}` (в `MOCK` — `http://localhost`);
явно задаётся для внешнего приложения или другого порта. Все запросы одного клиента используют
общий набор cookie: достаточно один раз выполнить login-запрос, и cookie уйдут и в HTTP-вызовы,
и в SSE-подписку, и в WebSocket-handshake этого клиента. Сбросить сохранённые cookie можно методом
`clearCookies()`.

Ведущий `/` в URL заменяет путь `baseUrl`, а не дополняет его. Чтобы сохранить префикс, например
`/admin/`, используйте в запросах путь без ведущего `/`.

Статусы `4xx` и `5xx` выбрасывают исключение, как у `RestTemplate`; тело ответа и заголовки
доступны в исключении. Исключения `4xx` и `5xx` (их подтипы) восстанавливаются из ожидаемого
XML по `statusCode`, `responseHeaders` и `message`.

В окружении `MOCK` HTTP-запросы идут через `MockMvc` (нужен `@AutoConfigureMockMvc`). SSE и
WebSocket требуют реального сервера (`RANDOM_PORT` или `DEFINED_PORT`); в `MOCK` они завершаются
понятной ошибкой.

Сквозные заголовки (например, авторизацию) добавляет бин `TestHttpClientCustomizer`. Если заголовки
не зависят от запроса, достаточно фабрики `headers(...)`:

```java
@Bean
TestHttpClientCustomizer authCustomizer() {
    return TestHttpClientCustomizer.headers(headers -> headers.setBearerAuth(currentToken()));
}
```

Полный вариант колбэка получает клиента, HTTP-метод и зарезолвленный абсолютный URI — например,
чтобы взять токен клиента или подписать запрос:

```java
@Bean
TestHttpClientCustomizer authCustomizer() {
    return (client, method, uri, headers) -> {
        headers.setBearerAuth(tokenOf(client.getName()));
        headers.set("X-Signature", sign(method, uri));
    };
}
```

Для SSE-подписок и WebSocket-handshake метод всегда `GET`.

### Маппер клиента

JSON-тела HTTP-запросов, данные SSE и WebSocket-кадров преобразуются одним маппером клиента.
По умолчанию он устроен как у `RestTemplate`: неизвестные свойства игнорируются, даты пишутся
в ISO-формате. Мапперы, объявленные в контексте теста, сами по себе не используются — результат
не зависит от того, какие ещё бины есть в контексте.

Свой маппер подключается явно через `objectMapperRef` в объявлении клиента:

```java
@EnableTestWeb(httpClients =
        @EnableTestWeb.HttpClient(objectMapperRef = "clientMapper"))
```

Это не то же самое, что `object-mapper-ref` в конфигурации `request`/`response` endpoint-а:
тот управляет сериализацией стаб-запросов и ответов.

Маппер клиента настраивается отдельным бином `TestHttpClientMapperCustomizer`. Он вызывается
один раз при создании клиента после разрешения `objectMapperRef`; кастомайеры применяются по
порядку. Маппер может быть общим бином контекста, поэтому меняйте настройки на копии:

```java
@Bean
TestHttpClientMapperCustomizer mapperCustomizer() {
    return mapper -> mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
}
```

Подключения SSE и WebSocket объявляются init-элементами и описываются обычным запросом:

```xml
<init type="SseConnect" connection="events">
    <request>
        <url>/event/subscribe</url>
        <method>GET</method>
    </request>
    <dataType>EventDto</dataType>
</init>

<init type="WebSocketConnect" client="admin" connection="chat">
    <request>
        <url>/ws/chat</url>
        <method>GET</method>
    </request>
    <dataType>ChatMessage</dataType>
</init>
```

Атрибут `client` задаёт клиента, который открывает соединение. Его можно не указывать, только если
объявлен один клиент; при нескольких клиентах без атрибута соединение завершается ошибкой со
списком доступных имён. Если `connection` не указан, используется имя `default`. Объявление без
`request` не открывает соединение: с `connection` оно закрывает только это соединение, а без
`connection` — все соединения транспорта (`<init type="SseConnect"/>` или
`<init type="WebSocketConnect"/>`). Необязательный элемент `<connectTimeout>` переопределяет общий
`connect-timeout` для этого соединения; значение — ISO-8601 duration, например `PT1S`.

Принятые события и кадры проверяются обычными outbound-сообщениями:

```xml
<outboundMessage type="Sse" connection="events" url="/event/subscribe">
    <event>notification</event>
    <id>1</id>
    <data type="EventDto">...</data>
</outboundMessage>

<outboundMessage type="WebSocketMessage" connection="chat" url="/ws/chat">
    <frameType>TEXT</frameType>
    <payload type="ChatMessage">
        <text>echo</text>
    </payload>
</outboundMessage>
```

В outbound-сообщении `url` должен совпадать с `url` из init клиентского соединения или с `path`
endpoint мок-сервера: библиотека не нормализует значение.

Кадр в приложение отправляется inbound-сообщением:

```xml
<inboundMessage type="WebSocketMessage" connection="chat" url="/ws/chat">
    <frameType>TEXT</frameType>
    <expectResponse>true</expectResponse>
    <payload type="ChatMessage">
        <text>hello</text>
    </payload>
</inboundMessage>
```

`expectResponse` заставляет ожидание дождаться ответного кадра от приложения. Он нужен для
сценариев «запрос-ответ»: для Spring WebSocket-эндпоинтов обработка отправленного кадра ожидается
и без него, а для native-эндпоинтов `expectResponse` — основной способ дождаться ответа.

Повторный init с тем же `connection` и тем же `client` закрывает старое соединение и открывает
новое. То же имя соединения у другого клиента — ошибка: для SSE всегда, для WebSocket — пока
соединение открыто. Объявление без `request` с `connection` закрывает одно именованное
соединение, а без `connection` — все соединения транспорта.

Открытые соединения хранятся в состоянии инициализации. Объявление в контейнере действует на всё
его поддерево, в `Case` — на все его `Part`, в `Part` накапливается до конца кейса. В `Part` без
нового объявления соединения предыдущих частей остаются открытыми. При переходе к следующему
`Case` без объявления соединения закрываются, а состояние delivery очищается. Если соединение
объявлено в контейнере, пустое `<init type="SseConnect"/>` в `Case` закрывает его в этом кейсе, а
в следующем кейсе соединение восстанавливается. Одинаковое объявление из контейнера с
`applyTo="TestCase"` не переоткрывает живое соединение; для нового соединения в каждом кейсе
объявляйте его в самом кейсе. SSE и WebSocket имеют независимые состояния: закрытие одного
транспорта не влияет на другой.

Несколько клиентских WebSocket-соединений на один endpoint не влияют друг на друга: кадры одного
соединения не закрывают ожидание другого, а кадры, пришедшие после закрытия соединения,
игнорируются.

События SSE, записанные без открытой подписки или пришедшие после её закрытия и очистки состояния,
не проверяются. Part не завершится раньше, чем событие станет доступно для сравнения.

`dataType` задаёт тип данных для сравнения у клиентских соединений. Имя класса разрешается
через зарегистрированные тестовые типы, поэтому можно писать короткое имя (`EventDto`,
`ChatMessage`). Без `dataType` данные SSE остаются строкой, а кадры WebSocket — строкой или
`byte[]`.

Имена клиентских соединений не должны совпадать с именами мок-серверов: атрибут `connection`
используется в обоих случаях.

Настройки клиента задаются свойствами (значения по умолчанию указаны в примере):

```yaml
integration:
  testing:
    web:
      client:
        request-timeout: 30s
        connect-timeout: 5s
        first-frame-timeout: 250ms
        delivery-timeout: 10s
        await-handled-frames: true
```

`request-timeout` ограничивает обычный HTTP-запрос, `connect-timeout` — установку SSE-подписки,
WebSocket-handshake и отправку кадра WebSocket, `delivery-timeout` — ожидание событий и кадров от
приложения, включая ожидание обработки отправленных тестом кадров. Объявление соединения может
переопределить `connect-timeout` своим элементом `connectTimeout`; см. init-элементы выше.

`first-frame-timeout` ограничивает ожидание готовности WebSocket после handshake. Для Spring
WebSocket клиент дожидается, пока приложение завершит установку соединения и отправит начальные
кадры. Для native-эндпоинтов сигнала готовности нет, поэтому клиент выжидает `first-frame-timeout`
(если соединение не закроется раньше). Таймаут не является ошибкой: endpoint без начального кадра
просто продолжает работу. Значение `0` отключает это ожидание. Если приложение долго устанавливает
соединение, увеличьте таймаут: иначе клиент не получит сигнал готовности и автоматическое ожидание
обработки кадров для этого соединения не включится.

`await-handled-frames` управляет ожиданием обработки кадров, отправленных тестом через клиентское
соединение. По умолчанию ожидание включено: следующий Part начинается, когда обработчик кадра вернул
управление. Ожидание работает для Spring WebSocket-эндпоинтов, у которых клиент получил сигнал
готовности; для native-эндпоинтов (например, `@ServerEndpoint`) оно не применяется. Кадры,
отправленные через мок-сервер, этим свойством не покрываются: мок ожидает только запись кадра, а
обработку приложением описывают аннотации ожидания. Отключите свойство, если обработчик передаёт
работу в executor и возврат обработчика не является границей.

## Конфигурация

```yaml
integration:
  testing:
    web:
      max-content-length: 1MB
      servers:
        default:
          http:
            - path: /api/v1/charge
              request:
                type: json
                target-class: com.example.dto.ChargeRequest
              response:
                type: json
              methods:
                POST:
                  response:
                    type: json
          websockets:
            - path: /api/ws/chat
              request:
                type: json
                target-class: com.example.dto.ChatMessage
              response:
                type: json
          sse:
            - path: /api/stream/quotes
              response:
                type: json

        billingGateway:
          ssl: true
```

Сервер поднимается только при явной конфигурации `integration.testing.web.servers.<имя>`. Сервер
объявляется любым свойством под своим именем: достаточно секции `http`, `websockets`, `sse` или
поля `ssl`/`host`/`port`, отдельный маркер не нужен. Неявного сервера `default` нет: если
мок-сервер не объявлен, сервер не запускается. Поэтому аннотацию `@EnableTestWeb` можно использовать
в тестах, которым нужны только клиенты к приложению: в окружении `MOCK` они работают через
`MockMvc` без мок-сервера.

`port` по умолчанию `0`: операционная система выбирает свободный порт. Фактический порт
публикуется в `integration.testing.web.servers.<имя>.port`, адрес — в
`integration.testing.web.servers.<имя>.url`. Чтобы занять фиксированный порт, укажите `port` явно.
Поле `url` в конфигурации сервера заполняется фреймворком; задавать его не нужно.

Глобальные `integration.testing.web.host` и `integration.testing.web.ssl` задают значения по
умолчанию для всех серверов (по умолчанию `localhost` и `false`); сервер может переопределить их
у себя. `port` задаётся только на уровне сервера. Дубли путей endpoint-ов и некорректные
serde-настройки обнаруживаются при старте контекста.

При `ssl: true` мок-сервер использует самоподписанный сертификат для своего `host`, а его `url`
начинается с `https://`. Тестовые клиенты доверяют такому сертификату. Если приложение под тестом
само обращается к мок-серверу по HTTPS, доверие к сертификату нужно настроить в приложении.

Глобальное `integration.testing.web.max-content-length` задаёт максимальный размер тела HTTP-запроса,
принимаемого мок-сервером (по умолчанию `1MB`). Значение задаётся в формате `DataSize`
(например, `1MB` или `4KB`) и только глобально: на уровне сервера этого свойства нет. Запрос
большего размера отклоняется с `413 Request Entity Too Large` до сопоставления со стабом.
WebSocket-кадры этим лимитом не ограничены.

Endpoints перечисляются списком, путь задаётся полем `path`. У HTTP-endpoint-а можно задать
`methods` — переопределения для конкретного HTTP-метода; незаданные `request`, `response` и
`excluded-fields` наследуются от endpoint-а.

`request` описывает чтение входящего запроса, `response` — запись ответа. Для WebSocket `request`
задаёт разбор кадров, которые приложение отправляет в мок-сервер, а `response` — сериализацию
кадров, которые мок отправляет приложению. Для SSE задаётся только `response`. Если формат не
задан явно, он определяется по заголовку `Content-Type`:

| `Content-Type`                                                                 | Формат            |
|--------------------------------------------------------------------------------|-------------------|
| `application/json`, `text/json`, `*+json`                                      | `json`            |
| `application/xml`, `text/xml`, `*+xml`                                         | `xml`             |
| `application/yaml`, `application/x-yaml`, `text/yaml`, `text/x-yaml`, `*+yaml` | `yaml`            |
| `application/x-www-form-urlencoded`                                            | `form-urlencoded` |
| `application/octet-stream`                                                     | `bytes`           |
| прочие `text/*`                                                                | `string`          |

Параметры `Content-Type` (например, `charset`) игнорируются.

Явно заданные `type`/`bean-ref` всегда выигрывают. Если `target-class` не задан, тип запроса
берётся из объявленного в стабе тела (`<body type="...">`). Чтобы тело запроса вообще
сопоставлялось со стабом, HTTP-endpoint должен быть объявлен в конфигурации сервера, даже если
`request` у него пустой. Если `Content-Type` не распознан, формат нужно задать явно.

Для ответа формат определяется по `Content-Type` из заголовков стаб-ответа, если
`response.type` не задан. Если у ответа есть тело и не заданы ни `response.type`, ни
распознаваемый `Content-Type`, сервер завершает запрос с `500`.

`json`, `xml` и `yaml` работают без отдельного бина `ObjectMapper`: при первом использовании
создаётся стандартный mapper. Свой mapper можно указать через `object-mapper-ref`.

### form-urlencoded

Формат `form-urlencoded` читает тело как набор параметров. Повторяющиеся параметры
сохраняются в `LinkedMultiValueMapStringString`:

```xml
<body type="LinkedMultiValueMapStringString">
    <amount>100.00</amount>
    <tag>a</tag>
    <tag>b</tag>
</body>
```

Если объявить тело как POJO, параметры раскладываются по свойствам. Работают
`@JsonProperty`, `BigDecimal`, enum и вложенные имена через точку. Для запросов с
динамическими полями (например, подписью) удобно сделать тестовый DTO с
`@JsonIgnoreProperties(ignoreUnknown = true)` и описать в нём только значимые поля:

```xml
<body type="ChargeRequest">
    <amount type="BigDecimal">100.00</amount>
    <currency>USD</currency>
</body>
```

Кодировка — UTF-8. Значения кодируются и декодируются по правилам
`application/x-www-form-urlencoded` (`+` для пробела, percent-encoding).

## HTTP-стабы

```xml
<webStubCall name="default">
    <request>
        <url>/api/v1/charge</url>
        <method>POST</method>
        <headers>
            <Authorization>Bearer secret-token</Authorization>
        </headers>
        <body type="ChargeRequestDto">
            <amount type="BigDecimal">100.00</amount>
            <currency>USD</currency>
        </body>
    </request>
    <response status="503">
        <body>Temporary Unavailable</body>
    </response>
    <response fault="CONNECTION_RESET"/>
    <response status="200">
        <body type="ChargeResponseDto">
            <transactionId>tx-777</transactionId>
            <status>SUCCESS</status>
        </body>
    </response>
</webStubCall>
```

Атрибут `name` задаёт сервер, на котором действует стаб. Если атрибут не указан,
стаб применим к любому серверу. `anyArgs="true"` отключает проверку `<request>`: стаб
сопоставляется с любым запросом на выбранном сервере.

`webStubCall` можно объявлять в контейнере и в конкретном тесте. Стабы действуют на вложенные
тесты, а стаб, объявленный глубже, перекрывает родительский. Неиспользованные стабы удаляются из
leaf-тестов (`Part` или `Case` без частей) так же, как `<stubCall>`.

Стабы с точным путём проверяются раньше fallback-стабов: AntPath-шаблонов, стабов без `url`
и стабов без `<request>`. Внутри одной группы побеждает стаб, объявленный глубже, а на одном
уровне — объявленный раньше.

Незаданные части запроса не проверяются: без `method` подходит любой метод, без `headers` и
`body` — любые заголовки и тело. `url` сравнивается по пути, а query-параметры из `url` —
отдельно. Для заголовков и query каждое указанное значение должно присутствовать среди
фактических; лишние фактические значения не мешают. Исключённые через `excluded-fields` заголовки
и поля тела в сопоставлении не участвуют.

Тело запроса сравнивается после десериализации, поэтому HTTP-endpoint должен быть объявлен в
конфигурации сервера. Если endpoint не объявлен или `Content-Type` не распознан, запрос
завершается с `500`. Если тело не удалось разобрать по объявленному формату или оно не совпало,
стаб не подходит и возвращается `404`; несовпадение объявленного типа тела с `target-class` даёт
`500`.

Ответы задаются элементами `response` и выдаются по очереди; после последнего очередь
начинается сначала. С атрибутом `repeatLast="true"` последний ответ повторяется бесконечно.
У стаба должен быть хотя бы один `response`. Если `status` не указан, возвращается
`200`. Обрыв соединения задаётся атрибутом `fault` (`CONNECTION_RESET` или
`DROP_CONNECTION`). В одном `response` нельзя одновременно указывать `fault` и
`status`/`headers`/`body`.

```xml
<webStubCall name="default" repeatLast="true">
    <request>
        <url>/api/retry</url>
        <method>GET</method>
    </request>
    <response status="503">
        <body>Temporary Unavailable</body>
    </response>
    <response status="200">
        <body>ok</body>
    </response>
</webStubCall>
```

Незаданные части `<request>` уже работают как wildcard: без поля оно не проверяется, а
`anyArgs="true"` игнорирует весь `<request>` целиком.

Если запрос не совпал ни с одним стабом, мок-сервер возвращает `404`. HTTP-запросы к мок-серверу
не публикуются как outbound-сообщения: проверяется ответ приложения и его состояние.

## Ожидание завершения

`@EnableTestWeb` связывает ожидание с работой мок-серверов и клиентских соединений. HTTP-запрос,
WebSocket-кадр и SSE-чанк мок-сервера считаются активными, пока мок не завершит запись. Поэтому
тест не начинает проверки, пока мок не дописал данные.

Для клиентских SSE/WebSocket-соединений ожидание событий, которые приложение уже записало,
встроено: автоматически отслеживаются события с id, отправленные через Spring MVC, и
кадры, отправленные через Spring WebSocket. Каждый клиентский WebSocket-сеанс отслеживается
отдельно: кадр, отправленный приложением в сессию одного соединения, закрывает ожидание только
этого соединения, а кадры других соединений на том же пути на него не влияют. Кадры, отправленные
в сессии, которые тест не открывал, не ожидаются. Для SSE события с id, записанные при открытой
подписке, ожидаются; после закрытия подписки или очистки состояния поздние события отбрасываются.
Для SSE-серверов не на Spring MVC, событий без id и native WebSocket-эндпоинтов ожидание описывают
аннотации на стороне приложения.

Обработку входящих кадров, отправленных тестом через клиентское соединение, библиотека отслеживает
сама: следующий Part начинается, когда обработчик кадра вернул управление. Если обработчик бросил
исключение, кадр всё равно считается обработанным, поэтому ожидание не зависает. Тесту не нужен
собственный опрос состояния приложения после отправки кадра. Ограничение: возврат обработчика не
означает завершения работы, которую он передал в executor. Для такой работы нужны аннотации
ожидания — например, `@QueueLikeAwait` для очереди или `@MethodPairAwait` для пары методов.
Кадры, отправленные через мок-сервер, так не отслеживаются: мок ожидает только запись кадра, а
обработку приложением описывают те же аннотации, что и для SSE.

При превышении `delivery-timeout` тест падает с `SSE delivery timeout`, `WebSocket delivery timeout`
или `WebSocket handling timeout` и диагностикой: списком неполученных событий/кадров или
счётчиками отправленных и обработанных кадров.

Момент, когда приложение прочитало SSE-событие, библиотека узнать не может: у протокола нет
подтверждения. Обработку на стороне приложения описывают аннотации ожидания — для SSE достаточно
`@MethodCountingAwait` с pointcut на метод-обработчик:

```java
@MethodCountingAwait(pointcut = "t.name('com.app.SseEventListener') && m.name('onEvent')")
public class SseEventListener {
    void onEvent(Event event) {
        ...
    }
}
```

После отправки события тест дожидается выхода из `onEvent`; дальше каскад продолжается в БД,
Kafka и Redis. `@MethodPairAwait` для пары «отправлено/обработано» не нужен.

## SSE

```xml
<inboundMessage type="Sse" connection="default" url="/api/stream/quotes">
    <event>quote</event>
    <id>1</id>
    <data type="Quote">
        <symbol>BTCUSD</symbol>
        <price type="BigDecimal">100.00</price>
    </data>
</inboundMessage>
```

`Sse` отправляется в приложение только через мок-сервер: `connection` — имя мок-сервера из
конфигурации, `url` — путь SSE-endpoint. Событие может содержать `event`, `id`, `data` и `comment`;
любое из полей можно не указывать. `data` и `comment` поддерживают многострочные значения.
Формат `data` задаётся в `response` SSE-endpoint-а. Чтобы отправить событие, у приложения должна
быть открыта подписка на этот endpoint; иначе тест получит ошибку.

События, полученные клиентской подпиской, проверяются блоком `<outboundMessage type="Sse">`.
В нём `connection` — имя соединения из `SseConnect`, а `url` должен совпадать с `url` из init.

## WebSocket

```xml
<inboundMessage type="WebSocketMessage" connection="default" url="/api/ws/chat">
    <frameType>TEXT</frameType>
    <payload type="ChatMessage">
        <text>world</text>
    </payload>
</inboundMessage>
```

`connection` — имя мок-сервера или клиентского соединения. Если указано имя клиентского соединения,
кадр отправит тест через это соединение; если имя мок-сервера — мок-сервер. Соединение должно быть
открыто, иначе тест получит ошибку. `frameType` — `TEXT` или `BINARY`; если не указан, `byte[]` и
`ByteBuffer` считаются `BINARY`, остальное — `TEXT`. Для клиентского соединения `expectResponse`
заставляет ожидание дождаться ответного кадра; для кадра через мок-сервер этот атрибут не
применяется.

WebSocket-субпротокол задаётся заголовком `Sec-WebSocket-Protocol` в `request` init-элемента
`WebSocketConnect`.

Входящие кадры от приложения проверяются блоком `<outboundMessage>` с типом
`WebSocketMessage`. Кадры, которые приложение отправляет в мок-сервер, тоже попадают в
outbound-сообщения; `connection` в этом случае — имя мок-сервера.

## Ограничения текущей реализации

- Тест отправляет кадр WebSocket одним фрагментом; фрагментированные кадры от приложения
  собираются автоматически.
- SSE и WebSocket-клиент работают только в `RANDOM_PORT` и `DEFINED_PORT`: `MOCK` не умеет
  стримить.
- Мок-сервер работает по HTTP/1.1 и не разбирает `multipart` и сжатые тела: их нужно передавать
  как `bytes` или `string`.
- SSE-endpoint мок-сервера принимает только `GET`; WebSocket-endpoint — только запрос с
  заголовком `Upgrade`.
- Для WebSocket и SSE пути точные; для HTTP поддерживаются AntPath-шаблоны.
- Мок-сервер принимает WebSocket-кадры размером не более 64 КБ.
- Для клиентских WebSocket-соединений к приложению отслеживаются только сессии, открытые тестом:
  кадры из других сессий не попадают в outbound-сообщения. Кадры, которые приложение отправляет
  в мок-сервер, отслеживаются независимо от того, открывал ли тест соединение.
- Служебные заголовки транспорта (`Host`, `Content-Length`, `Connection` и подобные) игнорируются
  при отправке запроса тестовым клиентом в embedded-окружении.
