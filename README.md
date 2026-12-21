# Автомойка

Абдулатипов Каримула Магомедрасулович, группа 3П2.24. Введение в DevSecOps, 2026.

Система регистрирует водителей, принимает автомобиль на мойку, хранит программу, цену в рублях и отметку о готовности. Отправку SMS заменяет журнал. В учебной версии нет авторизации. Используйте вымышленные данные.

## Запуск

В Windows с установленными Docker Desktop и Git for Windows можно дважды щёлкнуть [Start-Carwash.cmd](Start-Carwash.cmd). Скрипт запускает Docker, готовит .env при первом старте, собирает проект и проверяет три сервиса.

Для запуска вручную нужны Docker с Compose, Bash, curl и Python 3 для тестов. В Windows откройте Git Bash в папке проекта или используйте WSL с интеграцией Docker Desktop.

```bash
bash scripts/init.sh
docker compose up -d --build --wait
docker compose ps
./scripts/check.sh
```

Скрипт один раз создаёт .env со случайным паролем и вызывает chmod 600. Для POSIX-прав работайте в домашней директории Linux. Альтернативный вариант — скопировать .env.example в .env и заполнить DB_PASSWORD. Для локальной сборки достаточно DOCKERHUB_USER=local. При повторном запуске не меняйте пароль существующего тома. Запуск из подготовленной папки выполняется командой `docker compose up -d`.

## Состав и маршруты

| Контейнер | Назначение | Путь через nginx |
|---|---|---|
|gateway|nginx 1.27, лимит 5 запросов/с на IP, burst 10|GET /health|
|drivers|Java 21, Spring Boot, CRUD водителей|/api/drivers|
|washes|Java 21, Spring Boot, CRUD моек, вызовы drivers и notify|/api/washes|
|notify|Журнал последних 500 уведомлений|GET /api/notifications|
|db|PostgreSQL 16, таблицы drivers и washes, том db_data|Внутренняя сеть|
|redis|Redis 7, ключ washes:all на 30 секунд|Внутренняя сеть|

Внешний вход доступен только на 127.0.0.1:8080. Для первых двух коллекций применяются GET и POST, для отдельной записи с /{id} — GET, PUT и DELETE. Проверки здоровья сервисов доступны по /health/drivers, /health/washes и /health/notify.

## Демонстрация

```bash
URL=http://127.0.0.1:8080/api
curl -sS "$URL/drivers" -H 'Content-Type: application/json' -d '{"fullName":"Иван Петров","phone":"000-11-22"}'
# В следующей команде подставьте полученный id водителя вместо 1.
curl -i "$URL/washes" -H 'Content-Type: application/json' -d '{"driverId":1,"carNumber":"А123ВС05","program":"Комплекс","price":900,"finished":false}'
curl -sS "$URL/notifications"
docker compose logs notify
curl -i "$URL/washes"
curl -i "$URL/washes"
./scripts/check.sh
```

На повторном чтении ожидается X-Cache: HIT. Если справочник не содержит водителя, ответ будет 400. Недоступность drivers приводит к 503. Ошибка доставки в notify не отменяет создание мойки.

## Проверки и публикация

[Релиз v1.0.0](https://github.com/abdulatipov2008-hub/carwash-system/tree/v1.0.0) прошёл [контейнерные проверки](https://github.com/abdulatipov2008-hub/carwash-system/actions/runs/50892450933). PostgreSQL сохранил запись после перезапуска, Redis вернул TTL 29 секунд, шесть запросов попеременно попали в две копии washes.

Для публикации из GitHub сохраните логин Docker Hub в `DOCKERHUB_USER` и токен с правами чтения и записи в `DOCKERHUB_TOKEN` в разделе Secrets and variables → Actions. Откройте [Docker Hub](https://github.com/abdulatipov2008-hub/carwash-system/actions/workflows/dockerhub.yml), нажмите Run workflow и выберите main. Задание публикует три образа, загружает их обратно и проверяет запуск без сборки.

- `python3 scripts/scenario.py` выполняет CRUD, проверяет отклонение неверных данных, уведомление и сброс кэша. Удаляет только созданные им записи.
- `bash scripts/verify.sh` дополнительно проверяет 404, 429, два экземпляра washes и сохранность после down/up. Временно останавливает учебный стенд, сохраняет том и возвращает одну копию. Запускайте без параллельной нагрузки.
- `docker compose down` останавливает стенд. Не добавляйте -v, если нужны данные.
- [GitHub Actions](https://github.com/abdulatipov2008-hub/carwash-system/actions) проверяет конфигурацию, собирает образы и запускает интеграционные проверки по [сценарию CI](.github/workflows/ci.yml).
- Для публикации укажите свой логин Docker Hub в .env и выполните `bash scripts/registry.sh`. Выполняются вход, сборка, push, pull и запуск с --no-build. Теги внутри выбранного пространства имён — carwash-drivers:1.0, carwash-washes:1.0 и carwash-notify:1.0. [Репозитории Docker Hub](https://hub.docker.com/repositories). Публикация требует отдельной учётной записи.

## Документация

[Архитектура и путь запроса](docs/architecture.md) · [Контекст](docs/c4-context.png) · [Контейнеры](docs/c4-container.png) · [Компоненты](docs/c4-component.png) · [Путь запроса](docs/request-flow.png) · [Безопасность](docs/security.md) · [Конфликт Git](git-conflict.md) · [Вопросы к защите](docs/defense.md).

## Портфолио

- Паспорт проекта [DOCX](portfolio/Pasport_proekta_Abdulatipov.docx) и [PDF](portfolio/Pasport_proekta_Abdulatipov.pdf).
- Презентация [PPTX](portfolio/Prezentatsiya_Abdulatipov.pptx) и [PDF](portfolio/Prezentatsiya_Abdulatipov.pdf).
- [Отчёт со скриншотами](portfolio/Otchet_Abdulatipov.pdf).
