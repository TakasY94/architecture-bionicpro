from datetime import datetime, timedelta
from airflow import DAG
from airflow.providers.postgres.operators.postgres import PostgresOperator
from airflow.operators.python import PythonOperator
from airflow.models import Variable
import pandas as pd
import logging

default_args = {
    'owner': 'airflow',
    'depends_on_past': False,
    'email_on_failure': False,
    'email_on_retry': False,
    'retries': 1,
    'retry_delay': timedelta(minutes=5),
}

def fetch_clients_from_clickhouse(**context):
    """
    Fetch clients data from ClickHouse and save to XCom
    """
    from clickhouse_driver import Client
    
    # ClickHouse connection parameters
    client = Client(
        host='clickhouse',
        port=9000,
        user='admin',
        password='admin',
        database='crm_olap'
    )
    
    # Query to get all clients from ClickHouse
    query = """
    SELECT 
        user_id,
        prosthesis_type,
        created_at,
        updated_at
    FROM crm_olap.clients_latest
    """
    
    logging.info("Fetching clients from ClickHouse...")
    
    # Execute query and get results
    result = client.execute(query)
    
    # Convert to DataFrame
    df = pd.DataFrame(
        result,
        columns=['user_id', 'prosthesis_type', 'created_at', 'updated_at']
    )
    
    logging.info(f"Fetched {len(df)} clients from ClickHouse")
    
    # Save to XCom
    context['ti'].xcom_push(key='clients_df', value=df.to_json(orient='split'))
    
    return df.shape[0]

def fetch_telemetry_from_postgres(**context):
    """
    Fetch telemetry data from PostgreSQL and save to XCom
    """
    from airflow.providers.postgres.hooks.postgres import PostgresHook
    
    hook = PostgresHook(postgres_conn_id='postgres_default')
    
    # Calculate date range for last 30 days
    period_end = datetime.now().date()
    period_start = period_end - timedelta(days=29)
    
    # Query to get telemetry statistics for last 30 days
    query = f"""
    WITH period AS (
        SELECT 
            '{period_start}'::date AS period_start,
            '{period_end}'::date AS period_end
    ),
    stats AS (
        SELECT 
            t.user_id,
            COUNT(DISTINCT DATE(t.event_time)) FILTER (WHERE t.usage_duration_sec >= 3600) AS days_worn,
            SUM(t.usage_duration_sec) / 3600.0                                             AS total_usage_hours,
            AVG(t.usage_duration_sec::numeric / 3600.0) FILTER (WHERE t.usage_duration_sec >= 3600) AS avg_daily_wear_hours,
            
            SUM(t.steps)         AS total_steps,
            SUM(t.grasp_count)   AS total_grasps,
            SUM(CASE WHEN t.fall_detected THEN 1 ELSE 0 END) AS fall_incidents,
            
            AVG(t.battery_level_pct)  AS avg_battery_pct,
            MAX(t.temperature_celsius) AS max_temp_c,
            COUNT(*) FILTER (WHERE t.error_code > 0) AS error_count,
            
            (SUM(t.usage_duration_sec) FILTER (WHERE t.activity_type IN ('walking','grasping','lifting'))::numeric /
             NULLIF(SUM(t.usage_duration_sec), 0)) * 100 AS active_time_pct
        FROM telemetry t
        WHERE t.event_time >= (SELECT period_start FROM period)
          AND t.event_time  <  (SELECT period_end + INTERVAL '1 day' FROM period)
        GROUP BY t.user_id
    )
    SELECT * FROM stats
    """
    
    logging.info(f"Fetching telemetry from PostgreSQL for period {period_start} to {period_end}...")
    df = hook.get_pandas_df(query)
    logging.info(f"Fetched {len(df)} telemetry records from PostgreSQL")
    
    # Save to XCom
    context['ti'].xcom_push(key='telemetry_df', value=df.to_json(orient='split'))
    context['ti'].xcom_push(key='period_start', value=period_start.isoformat())
    context['ti'].xcom_push(key='period_end', value=period_end.isoformat())
    
    return df.shape[0]

def generate_and_load_report(**context):
    """
    Combine clients and telemetry data, generate report, and load to ClickHouse
    """
    from clickhouse_driver import Client
    
    # Get data from XCom
    ti = context['ti']
    
    clients_json = ti.xcom_pull(task_ids='fetch_clients_from_clickhouse', key='clients_df')
    telemetry_json = ti.xcom_pull(task_ids='fetch_telemetry_from_postgres', key='telemetry_df')
    period_start = ti.xcom_pull(task_ids='fetch_telemetry_from_postgres', key='period_start')
    period_end = ti.xcom_pull(task_ids='fetch_telemetry_from_postgres', key='period_end')
    
    # Convert JSON back to DataFrames
    clients_df = pd.read_json(clients_json, orient='split')
    telemetry_df = pd.read_json(telemetry_json, orient='split')
    
    logging.info(f"Generating report for {len(clients_df)} clients...")
    
    # Merge clients with telemetry stats
    report_df = clients_df.merge(
        telemetry_df,
        on='user_id',
        how='left'
    )
    
    # Fill NaN values with 0 for numeric columns
    numeric_cols = ['days_worn', 'total_usage_hours', 'avg_daily_wear_hours', 
                   'total_steps', 'total_grasps', 'fall_incidents',
                   'avg_battery_pct', 'max_temp_c', 'error_count', 'active_time_pct']
    
    for col in numeric_cols:
        if col in report_df.columns:
            report_df[col] = report_df[col].fillna(0)
        else:
            report_df[col] = 0
    
    # Add period columns
    report_df['period_start'] = period_start
    report_df['period_end'] = period_end
    
    # Add progress note based on days_worn
    def get_progress_note(days_worn):
        if days_worn >= 25:
            return 'Отличная регулярность использования!'
        elif days_worn >= 15:
            return 'Хороший уровень — продолжайте в том же духе'
        else:
            return 'Стоит стараться носить протез чаще'
    
    report_df['progress_note'] = report_df['days_worn'].apply(get_progress_note)
    report_df['data_calculated_at'] = datetime.now().strftime('%Y-%m-%d %H:%M:%S')
    
    # Round numeric columns
    report_df['avg_daily_wear_hours'] = report_df['avg_daily_wear_hours'].round(1)
    report_df['total_usage_hours'] = report_df['total_usage_hours'].round(1)
    report_df['avg_battery_pct'] = report_df['avg_battery_pct'].round(1)
    report_df['max_temp_c'] = report_df['max_temp_c'].round(1)
    report_df['active_time_pct'] = report_df['active_time_pct'].round(1)
    
    # Convert to appropriate types
    report_df['days_worn'] = report_df['days_worn'].astype(int)
    report_df['total_steps'] = report_df['total_steps'].astype(int)
    report_df['total_grasps'] = report_df['total_grasps'].astype(int)
    report_df['error_count'] = report_df['error_count'].astype(int)
    report_df['fall_incidents'] = report_df['fall_incidents'].astype(int)
    
    logging.info(f"Generated report with {len(report_df)} rows")
    
    # Load to ClickHouse
    client = Client(
        host='clickhouse',
        port=9000,
        user='admin',
        password='admin',
        database='crm_olap'
    )
    
    # Create table if not exists (matching the schema from init.sql)
    create_table_sql = """
    CREATE TABLE IF NOT EXISTS crm_olap.report_last_30_days (
        user_id UUID,
        period_start Date,
        period_end Date,
        prosthesis_type String,
        days_worn UInt16,
        avg_daily_wear_hours Float32,
        total_usage_hours Float32,
        total_steps UInt64,
        total_grasps UInt32,
        avg_battery_level_pct Float32,
        max_temperature_c Float32,
        error_count UInt32,
        fall_incidents UInt16,
        primary_activity_pct Float32,
        progress_note String,
        data_calculated_at DateTime
    ) ENGINE = MergeTree()
    ORDER BY (user_id, period_start)
    """
    
    client.execute(create_table_sql)
    
    # Insert data
    for _, row in report_df.iterrows():
        insert_sql = f"""
        INSERT INTO crm_olap.report_last_30_days VALUES (
            '{row['user_id']}',
            '{row['period_start']}',
            '{row['period_end']}',
            '{row['prosthesis_type']}',
            {row['days_worn']},
            {row['avg_daily_wear_hours']},
            {row['total_usage_hours']},
            {row['total_steps']},
            {row['total_grasps']},
            {row['avg_battery_pct']},
            {row['max_temp_c']},
            {row['error_count']},
            {row['fall_incidents']},
            {row['active_time_pct']},
            '{row['progress_note']}',
            '{row['data_calculated_at']}'
        )
        """
        client.execute(insert_sql)
    
    logging.info(f"Loaded {len(report_df)} report rows to ClickHouse")
    return len(report_df)

with DAG(
    dag_id='prosthesis_report_etl_daily_v2',
    default_args=default_args,
    description='Ежедневное обновление отчёта по использованию протеза за последние 30 дней (CDC версия)',
    schedule_interval='0 3 * * *',          # каждый день в 03:00
    start_date=datetime(2026, 2, 15),       # yesterday, ensures immediate run
    catchup=False,
    max_active_runs=1,
    is_paused_upon_creation=False,
    tags=['reports', 'prosthesis', 'etl', 'cdc', 'clickhouse'],
) as dag:

    # Task 1: Fetch clients from ClickHouse
    fetch_clients = PythonOperator(
        task_id='fetch_clients_from_clickhouse',
        python_callable=fetch_clients_from_clickhouse,
        provide_context=True,
    )
    
    # Task 2: Fetch telemetry from PostgreSQL
    fetch_telemetry = PythonOperator(
        task_id='fetch_telemetry_from_postgres',
        python_callable=fetch_telemetry_from_postgres,
        provide_context=True,
    )
    
    # Task 3: Generate report and load to ClickHouse
    generate_report = PythonOperator(
        task_id='generate_and_load_report',
        python_callable=generate_and_load_report,
        provide_context=True,
    )
    
    # Set task dependencies
    fetch_clients >> fetch_telemetry >> generate_report