#!/usr/bin/env python3
"""
从 Tushare 拉取 A 股复权因子，写入 PostgreSQL 的 adj_factor 表。

用法（在 /root/AKShare 下执行）:
    # 自动模式：补缺失日期 + 最近 30 天
    ./venv/bin/python fetch_adj_factor.py

    # 手动指定范围
    ./venv/bin/python fetch_adj_factor.py 20210101 20261216
"""

import os
import sys
import time
from datetime import datetime, timedelta
from pathlib import Path

import psycopg2
from psycopg2.extras import execute_values
from dotenv import load_dotenv
import tushare as ts

load_dotenv(Path(__file__).resolve().with_name('.env'))

PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')
TUSHARE_TOKEN = os.getenv('TUSHARE_TOKEN')
SLEEP_SECONDS = float(os.getenv('ADJ_FACTOR_SLEEP', '0.5'))
REFRESH_DAYS = 30

if not TUSHARE_TOKEN:
    print("未找到 TUSHARE_TOKEN，请检查 .env 文件")
    sys.exit(1)

ts.set_token(TUSHARE_TOKEN)
pro = ts.pro_api()


def get_conn():
    return psycopg2.connect(
        host=PG_HOST,
        port=PG_PORT,
        dbname=PG_DBNAME,
        user=PG_USER,
        password=PG_PASSWORD
    )


def ensure_table(conn):
    with conn.cursor() as cur:
        cur.execute("""
            CREATE TABLE IF NOT EXISTS adj_factor (
                code        text NOT NULL,
                trade_date  text NOT NULL,
                adj_factor  double precision NOT NULL,
                update_time timestamptz NOT NULL DEFAULT now(),
                PRIMARY KEY (code, trade_date)
            )
        """)
        cur.execute("""
            CREATE INDEX IF NOT EXISTS idx_adj_factor_trade_date
            ON adj_factor (trade_date)
        """)
    conn.commit()


def get_trade_dates(start_date, end_date):
    df = pro.trade_cal(
        exchange='SSE',
        start_date=start_date,
        end_date=end_date,
        fields='cal_date,is_open'
    )
    if df is None or df.empty:
        return []
    df = df[df['is_open'].astype(str) == '1']
    return sorted(df['cal_date'].astype(str).tolist())


def get_target_dates(conn):
    if len(sys.argv) >= 3:
        return get_trade_dates(sys.argv[1], sys.argv[2])

    today = datetime.now().strftime('%Y%m%d')
    all_dates = get_trade_dates('20210101', today)

    with conn.cursor() as cur:
        cur.execute("SELECT DISTINCT trade_date FROM adj_factor")
        existing = {str(r[0]).replace('-', '') for r in cur.fetchall()}

    if not existing:
        print("adj_factor 表为空，执行全量回填")
        return all_dates

    cutoff = (datetime.now() - timedelta(days=REFRESH_DAYS)).strftime('%Y%m%d')
    return [d for d in all_dates if d not in existing or d >= cutoff]


def fetch_one_day(date_str):
    last_error = None
    for attempt in range(1, 6):
        try:
            return pro.adj_factor(
                trade_date=date_str,
                fields='ts_code,trade_date,adj_factor'
            )
        except Exception as e:
            last_error = e
            wait = min(2 ** attempt, 30)
            print(f"retry {attempt}/5 {date_str}: {e}; sleep {wait}s")
            time.sleep(wait)
    raise last_error


def main():
    conn = get_conn()
    ensure_table(conn)

    target_dates = get_target_dates(conn)
    print(f"本次需要处理的交易日: {len(target_dates)}")
    if not target_dates:
        conn.close()
        return

    cur = conn.cursor()
    upsert_sql = """
        INSERT INTO adj_factor (code, trade_date, adj_factor)
        VALUES %s
        ON CONFLICT (code, trade_date) DO UPDATE
        SET adj_factor = EXCLUDED.adj_factor,
            update_time = now()
    """

    total = 0
    for i, date_str in enumerate(target_dates, 1):
        try:
            df = fetch_one_day(date_str)
            if df is None or df.empty:
                print(f"[{i}/{len(target_dates)}] {date_str}: 无数据")
                continue

            df = df.dropna(subset=['adj_factor'])
            if df.empty:
                print(f"[{i}/{len(target_dates)}] {date_str}: 无有效数据")
                continue

            codes = df['ts_code'].astype(str).str.split('.').str[0]
            trade_dates = df['trade_date'].astype(str)
            trade_dates = (
                trade_dates.str[:4] + '-'
                + trade_dates.str[4:6] + '-'
                + trade_dates.str[6:8]
            )

            rows = [
                (code, trade_date, float(factor))
                for code, trade_date, factor in zip(
                    codes, trade_dates, df['adj_factor']
                )
            ]

            execute_values(cur, upsert_sql, rows, page_size=5000)
            conn.commit()
            total += len(rows)
            print(f"[{i}/{len(target_dates)}] {date_str}: {len(rows)} 条")

        except Exception as e:
            conn.rollback()
            print(f"[{i}/{len(target_dates)}] {date_str}: 失败 {e}")

        time.sleep(SLEEP_SECONDS)

    cur.close()
    conn.close()
    print(f"完成，共写入/更新 {total} 条")


if __name__ == '__main__':
    main()