# Архитектура «Автомойки»

## 1. Назначение

Водитель регистрирует машину, выбирает программу и проверяет готовность. В учебной версии клиент обращается к HTTP API на 127.0.0.1:8080. Отправку SMS заменяет запись в журнале.

## 2. C4 Context

```mermaid
C4Context
    Person(user, "Водитель", "Регистрирует автомобиль и проверяет готовность")
    System(sys, "Автомойка", "Учитывает водителей и мойки")
    System_Ext(sms, "SMS-шлюз", "Имитация в журнале notify-service")
    Rel(user, sys, "Создаёт и читает записи", "HTTP")
    Rel(sys, sms, "Фиксирует уведомление", "Имитация")
```

[Схема контекста](c4-context.png)

## 3. C4 Container

```mermaid
C4Container
    Person(user, "Водитель")
    System_Boundary(sys, "Автомойка") {
        Container(gw, "API Gateway", "nginx 1.27", "Маршруты, лимит и балансировка")
        Container(d, "drivers-service", "Spring Boot", "Справочник водителей")
        Container(w, "washes-service", "Spring Boot", "Учёт моек, одна или две копии")
        Container(n, "notify-service", "Spring Boot", "Журнал уведомлений")
        ContainerDb(db, "PostgreSQL 16", "SQL", "drivers и washes")
        ContainerDb(cache, "Redis 7", "Кэш", "washes:all, 30 секунд")
    }
    System_Ext(sms, "SMS-шлюз", "Имитация")
    Rel(user, gw, "Работает с API", "HTTP 8080")
    Rel(gw, d, "/api/drivers", "HTTP")
    Rel(gw, w, "/api/washes", "HTTP")
    Rel(gw, n, "/api/notifications", "HTTP")
    Rel(w, d, "Проверяет водителя", "HTTP")
    Rel(w, n, "Передаёт сообщение", "HTTP")
    Rel(w, db, "washes", "JDBC")
    Rel(d, db, "drivers", "JDBC")
    Rel(w, cache, "GET, SET, DEL")
    Rel(n, sms, "Пишет в лог")
```

[Схема контейнеров](c4-container.png)

## 4. C4 Component

```mermaid
C4Component
    Container(gw, "API Gateway", "nginx")
    Container_Boundary(api, "washes-service") {
        Component(ctrl, "WashController", "Spring Web", "Проверяет поля и управляет операцией")
        Component(jdbc, "JdbcTemplate", "Spring JDBC", "Параметризованные запросы")
        Component(rc, "RedisWashCache", "StringRedisTemplate", "Список моек")
        Component(http, "RestClient", "Spring Web", "Вызовы с тайм-аутами")
    }
    ContainerDb(db, "PostgreSQL", "16")
    ContainerDb(cache, "Redis", "7")
    Container(d, "drivers-service", "Spring Boot")
    Container(n, "notify-service", "Spring Boot")
    Rel(gw, ctrl, "/washes")
    Rel(ctrl, jdbc, "CRUD")
    Rel(ctrl, rc, "Чтение и сброс")
    Rel(ctrl, http, "HTTP")
    Rel(jdbc, db, "SQL")
    Rel(rc, cache, "GET, SET, DEL")
    Rel(http, d, "GET /drivers/id")
    Rel(http, n, "POST /notify")
```

[Компоненты](c4-component.png)

## 5. Путь запроса

```mermaid
sequenceDiagram
    actor U as Водитель
    participant G as nginx
    participant M as washes
    participant P as drivers
    participant D as PostgreSQL
    participant R as Redis
    participant N as notify
    U->>G: POST /api/washes
    G->>M: POST /washes
    M->>P: GET /drivers/1
    alt Водитель существует
        P-->>M: 200 OK
        M->>D: INSERT INTO washes
        D-->>M: id
        M->>R: DEL washes:all
        M->>N: POST /notify
        N-->>M: 202 Accepted
        M-->>G: 201 Created
        G-->>U: 201 + JSON
    else Водителя нет
        P-->>M: 404
        M-->>G: 400
        G-->>U: 400 + причина
    end
```

[Последовательность операций](request-flow.png)

При недоступности drivers сервис отвечает 503 до вставки. При сбое notify сохраняется результат 201, в журнале появляется предупреждение. Автоматической повторной доставки нет.

## 6. Роли компонентов

| Модуль | Технология | Ответственность |
|---|---|---|
|gateway|nginx|Единственная точка входа, 5 запросов в секунду с IP и краткий всплеск 10|
|drivers|Java 21, Spring Boot|ФИО, телефон и проверка существования|
|washes|Java 21, Spring Boot|Госномер, программа, цена в рублях и готовность|
|notify|Java 21, Spring Boot|До 500 последних сообщений в памяти и вывод в stdout|
|db|PostgreSQL 16|Две таблицы в базе app и том db_data|
|redis|Redis 7|Общий список моек для обеих копий|

## 7. Почему Redis

Диспетчер обновляет очередь чаще, чем меняется статус мойки. При MISS сервис читает базу и сохраняет сериализованный список на 30 секунд. При HIT отвечает из кэша. POST, PUT и DELETE сбрасывают ключ. При ошибке Redis запрос может обратиться к базе. Одновременная запись и заполнение кэша допускают устаревшие данные до истечения TTL.

## 8. Безопасность

Порт 8080 привязан к петлевому интерфейсу. Сеть backend изолирована. В Java-образах процесс работает от app. SQL получает значения через параметры. nginx скрывает версию, ограничивает частоту и отклоняет неизвестные маршруты. Файл .env исключён из Git. [Проверки и ограничения](security.md).
