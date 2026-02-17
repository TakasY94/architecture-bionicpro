-- Create database for OLAP data
CREATE DATABASE IF NOT EXISTS crm_olap;

-- Raw CDC events table (Kafka Engine) - schema matches Debezium JSON output (after unwrap)
CREATE TABLE IF NOT EXISTS crm_olap.clients_cdc
(
    `user_id` Int32,
    `user_name` String,
    `email` String,
    `age` Nullable(Int32),
    `prosthesis_type` String,
    `registration_date` Int32,  -- integer days since 1970-01-01
    `created_at` String         -- ISO 8601 string with fractional seconds and 'Z'
)
ENGINE = Kafka('kafka:9092', 'airflow_db.public.clients', 'clickhouse-consumer-group', 'JSONEachRow');

-- Target table for processed data (ReplacingMergeTree)
CREATE TABLE IF NOT EXISTS crm_olap.clients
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

-- Materialized view to populate target table from Kafka
CREATE MATERIALIZED VIEW IF NOT EXISTS crm_olap.clients_mv TO crm_olap.clients AS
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

-- Create reporting table (similar to report_last_30_days but in ClickHouse)
CREATE TABLE IF NOT EXISTS crm_olap.report_last_30_days
(
    `user_id` Int32,
    `period_start` Date,
    `period_end` Date,
    `prosthesis_type` String,
    `days_worn` UInt16,
    `avg_daily_wear_hours` Float64,
    `total_usage_hours` Float64,
    `total_steps` UInt64,
    `total_grasps` UInt32,
    `avg_battery_level_pct` Float64,
    `max_temperature_c` Float64,
    `error_count` UInt32,
    `fall_incidents` UInt16,
    `primary_activity_pct` Float64,
    `progress_note` String,
    `data_calculated_at` DateTime
)
ENGINE = MergeTree
ORDER BY (user_id, period_start)
PRIMARY KEY (user_id, period_start);

-- Create a view for easy querying of clients (latest version)
CREATE VIEW IF NOT EXISTS crm_olap.clients_latest AS
SELECT *
FROM crm_olap.clients
FINAL
WHERE user_id IS NOT NULL;