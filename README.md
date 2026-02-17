# Документация проекта BionicPRO

## Обзор проекта

Проект BionicPRO представляет собой систему для управления бионическими протезами, включающую CRM, сервисы аутентификации, генерации отчётов и аналитики. Основная цель проекта — создание безопасной, масштабируемой и производительной архитектуры для обработки данных о пользователях протезов.

## Структура проекта

```
architecture-bionicpro/
├── bionicpro-auth/              # Сервис аутентификации (Spring Boot)
├── bionicpro-reports/           # Сервис отчётов (Spring Boot)
├── frontend/                    # Фронтенд приложение
├── task1/                       # Задание 1: Диаграмма архитектуры решения
├── task2/                       # Задание 2: Диаграмма архитектуры решения
├── airflow/                     # Конфигурация Airflow
├── clickhouse/                  # Конфигурация ClickHouse
├── debezium/                    # Конфигурация Debezium для CDC
├── postgres-config/             # Конфигурация PostgreSQL
├── keycloak/                    # Конфигурация Keycloak
├── docker-compose.yaml          # Основной docker-compose файл
├── cdn/                         # Настройки Nginx выполняющего роль CDN
└── README.md                    # Описание проекта
```

## Выполненные задания

### Задание 1: Повышение безопасности системы

**Цель**: Усилить безопасность системы после взлома и утечки данных.

**Выполненные работы**:

1. **Реализация PKCE Flow**:
    - Обновлён фронтенд для использования PKCE Code Grant вместо Implicit Flow
    - Добавлена защита от атак с подменой кода авторизации

2. **Создание сервиса аутентификации (bionicpro-auth)**:
    - Реализован Spring Boot сервис для управления сессиями пользователей
    - Интеграция с Keycloak для получения access- и refresh-токенов
    - Генерация пользовательских сессий вместо прямой интеграции с Keycloak

3. **Обновление фронтенда**:
    - Изменён код для работы с сессиями через bionicpro-auth
    - Реализована безопасная передача токенов

4. **Интеграция Яндекс ID OAuth 2.0**:
    - Добавлена поддержка аутентификации через Яндекс ID
    - Обновлена конфигурация Keycloak

5. **Экспорт конфигурации Keycloak**:
    - Создан файл `keycloak/keycloak-results-export.json` с настройками realm
    - 
6 **Диаграмма архитектуры**:
   - Создана диаграмма архитектуры в [Архитектура](task1%2FBionicPRO_C4_model.drawio)

### Задание 2: Разработка сервиса отчётов

**Цель**: Создать сервис для генерации отчётов о работе протезов.

**Выполненные работы**:

   Источником данных CRM и телеметрии для проекта является PostgreSQL.(airflow_db)

1. **Создание сервиса отчётов (bionicpro-reports)**:
    - Spring Boot приложение с REST API
    - Изначальная интеграция с PostgreSQL для получения данных телеметрии
    - Реализация кэширования отчётов в Redis

2. **Реализация Airflow DAG**:
    - Создан DAG `prosthesis_report_etl_daily.py` для ежедневного обновления отчётов
    - Реализована агрегация данных за последние 30 дней
    - Добавлены метрики: дни ношения, часы использования, шаги, захваты и т.д.

3. **Безопасность доступа**:
    - Реализована проверка прав доступа пользователей
    - Пользователи видят только свои отчёты
    - Интеграция с Keycloak для проверки токенов
   
4. **Диаграмма архитектуры**:
   - Создана диаграмма архитектуры в [Архитектура](task2%2FBionicPRO_C4_model.drawio)

### Задание 3: Снижение нагрузки на базу данных

**Цель**: Оптимизировать хранение и доступ к большим объёмам данных.

**Выполненные работы**:

1. **Интеграция S3 и CDN**:
    - Реализована конфигурация MinIO как S3-совместимого хранилища
    - Настроен Nginx как reverse proxy для CDN
    - Создан сервис для хранения кэшированных отчётов в S3

2. **Конфигурация Nginx**:
    - Создан файл `nginx-cdn.conf` с настройками reverse proxy
    - Реализована отдача статических файлов через CDN
    - Настроено кэширование и сжатие

3. **Обновление docker-compose**:
    - Добавлены сервисы MinIO и Nginx
    - Настроены volumes для хранения данных

### Задание 4: Повышение оперативности и стабильности работы CRM

**Цель**: Реализовать CDC (Change Data Capture) для разделения OLTP и OLAP нагрузок.

**Выполненные работы**:

1. **Архитектура CDC**:
    - Разработана архитектура: PostgreSQL → Debezium → Kafka → ClickHouse

2. **Добавление сервисов в docker-compose**:
    - Zookeeper для координации Kafka
    - Kafka как message broker
    - Kafka Connect с Debezium для CDC
    - ClickHouse как OLAP база данных
    - Kafka UI для мониторинга

3. **Настройка PostgreSQL**:
    - Включена логическая репликация (wal_level = logical)
    - Обновлён `postgres-config/postgresql.conf`

4. **Конфигурация Debezium**:
    - Создан коннектор для таблицы `clients` в `debezium/connector.json`
    - Настроена публикация изменений в Kafka топик `airflow_db.public.clients`

5. **Схема ClickHouse**:
    - Создана база данных `crm_olap`
    - Таблица `clients_cdc` с Kafka Engine для потребления данных из Kafka
    - Таблица `clients` с ReplacingMergeTree для дедупликации по `_version`
    - Materialized View `clients_mv` для автоматического наполнения таблицы `clients`
    - Таблица `report_last_30_days` для хранения отчётов
    - View `clients_latest` для получения последней версии данных клиентов

6. **Обновление Airflow DAG**:
    - Создан новый DAG `prosthesis_report_etl_daily_v2.py`
    - Реализован трёхэтапный подход:
        1. `fetch_clients_from_clickhouse` - выгрузка данных клиентов из ClickHouse
        2. `fetch_telemetry_from_postgres` - выгрузка телеметрии из PostgreSQL
        3. `generate_and_load_report` - объединение данных и загрузка отчёта в ClickHouse
    - Используется `clickhouse-driver` для подключения к ClickHouse
    - Данные передаются между задачами через XCom (Airflow context)

7. **Обновление bionicpro-reports**:
    - Добавлена зависимость ClickHouse JDBC в `pom.xml`
    - Настроен datasource для ClickHouse в `application.yml`
    - Созданы репозитории для работы с ClickHouse:
        - `ClickHouseClientRepository` - для работы с данными клиентов
        - `ClickHouseReportRepository` - для работы с отчётами
    - Сервис теперь использует ClickHouse как основное хранилище для отчётов

## Детали реализации CDC

### Архитектура потока данных
```
PostgreSQL (OLTP) → Debezium → Kafka → ClickHouse (OLAP) → Materialized Views → Reporting API
```

### Схема данных ClickHouse

**Таблица clients_cdc (Kafka Engine)**:
```sql
CREATE TABLE crm_olap.clients_cdc (
    `user_id` Int32,
    `user_name` String,
    `email` String,
    `age` Nullable(Int32),
    `prosthesis_type` String,
    `registration_date` Int32,
    `created_at` String
) ENGINE = Kafka('kafka:9092', 'airflow_db.public.clients', 'clickhouse-consumer-group', 'JSONEachRow');
```

**Таблица clients (ReplacingMergeTree)**:
```sql
CREATE TABLE crm_olap.clients (
    `user_id` Int32,
    `user_name` String,
    `email` String,
    `age` Nullable(Int32),
    `prosthesis_type` String,
    `registration_date` Date,
    `created_at` DateTime,
    `updated_at` DateTime DEFAULT now(),
    `_version` UInt64 DEFAULT 1
) ENGINE = ReplacingMergeTree(_version)
ORDER BY (user_id)
PRIMARY KEY user_id;
```

**Materialized View clients_mv**:
```sql
CREATE MATERIALIZED VIEW crm_olap.clients_mv TO crm_olap.clients AS
SELECT 
    user_id,
    user_name,
    email,
    age,
    prosthesis_type,
    toDate(registration_date) as registration_date,
    parseDateTimeBestEffort(created_at) as created_at,
    now() as updated_at,
    toUnixTimestamp(now()) as _version
FROM crm_olap.clients_cdc;
```

**View clients_latest**:
```sql
CREATE VIEW crm_olap.clients_latest AS
SELECT *
FROM crm_olap.clients
FINAL
WHERE user_id IS NOT NULL;
```
## Запуск проекта


1. **docker-compose.yaml** - основные сервисы:
    - PostgreSQL (airflow_db) с логической репликацией
    - Zookeeper + Kafka
    - Kafka Connect с Debezium
    - ClickHouse (версия 24.3)
    - Kafka UI для мониторинга
    - Airflow для оркестрации ETL
    - bionicpro-auth и bionicpro-reports
    - MinIO для S3-хранилища
    - Nginx для CDN


### Запуск всех сервисов
```bash
docker-compose up -d
```

### Войти можно двумя способами с помощью keycloak и YandexId  
````
Keycloak user
   Логин: user1
   Пароль: password123
   
YandexId
 перед запуском поменять в скрипте airflow/db/init-db.sql адрес cat-alepsy@yandex.ru на свой

````

### Доступ к интерфейсам
- **Airflow UI**: http://localhost:8080
- **ClickHouse HTTP**: http://localhost:8123
- **Kafka UI**: http://localhost:8082
- **bionicpro-reports API**: http://localhost:8001
- **Frontend**: http://localhost:3000
