-- Drop existing dependent objects
DROP VIEW IF EXISTS crm_olap.clients_latest;
DROP MATERIALIZED VIEW IF EXISTS crm_olap.clients_mv;
DROP TABLE IF EXISTS crm_olap.clients;
DROP TABLE IF EXISTS crm_olap.clients_cdc;

-- Recreate clients_cdc with schema matching the actual JSON (without _op, _ts_ms, id)
CREATE TABLE crm_olap.clients_cdc
(
    `user_id` Int32,
    `user_name` String,
    `email` String,
    `age` Nullable(Int32),
    `prosthesis_type` String,
    `registration_date` Date,
    `created_at` DateTime
)
ENGINE = Kafka('kafka:9092', 'airflow_db.public.clients', 'clickhouse-consumer-group', 'JSONEachRow');

-- Target table for processed data (ReplacingMergeTree)
CREATE TABLE crm_olap.clients
(
    `user_id` Int32,
    `user_name` String,
    `email` String,
    `age` Nullable(Int32),
    `prosthesis_type` String,
    `registration_date` Date,
    `created_at` DateTime,
    `updated_at` DateTime DEFAULT now(),
    `_version` UInt64 DEFAULT 1
)
ENGINE = ReplacingMergeTree(_version)
ORDER BY (user_id)
PRIMARY KEY user_id;

-- Materialized view to populate target table from Kafka (no _op filter)
CREATE MATERIALIZED VIEW crm_olap.clients_mv TO crm_olap.clients AS
SELECT 
    user_id,
    user_name,
    email,
    age,
    prosthesis_type,
    registration_date,
    created_at,
    now() as updated_at,
    toUnixTimestamp(now()) as _version
FROM crm_olap.clients_cdc;

-- Recreate the latest view
CREATE VIEW crm_olap.clients_latest AS
SELECT *
FROM crm_olap.clients
FINAL
WHERE user_id IS NOT NULL;