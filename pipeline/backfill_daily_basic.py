#!/usr/bin/env python3
"""
一次性补全历史每日估值数据（从 2021-01-01 到最近交易日）
使用 Tushare daily_basic 接口，逐日抓取，写入 daily_basic 表
每次请求间隔 0.5 秒，避免触发限流
"""
import tushare as ts
import pandas as pd
import psycopg2
import os
import time
import sys
from datetime import datetime, timedelta
from dotenv import load_dotenv

load_dotenv()

PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')
TUSHARE_TOKEN = os.getenv('TUSHARE_TOKEN')

if not TUSHARE_TOKEN:
    print("❌ 未找到 TUSHARE_TOKEN")
    exit(1)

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

def save_to_pg(df, table_name, pk_cols):
    if df.empty:
        return
    conn = get_conn()
    cur = conn.cursor()
    cols = list(df.columns)
    placeholders = ', '.join(['%s'] * len(cols))
    col_names = ', '.join(cols)

    # 建表（若不存在）
    create_sql = f'CREATE TABLE IF NOT EXISTS {table_name} ('
    for col in cols:
        if col in ['代码', '日期']:
            create_sql += f'{col} TEXT, '
        else:
            create_sql += f'{col} REAL, '
    create_sql += 'update_time TEXT'
    if pk_cols:
        create_sql += f', PRIMARY KEY ({", ".join(pk_cols)})'
    create_sql += ')'
    cur.execute(create_sql)

    # 先删后插（主键冲突处理）
    for _, row in df.iterrows():
        cond = ' AND '.join([f'{col} = %s' for col in pk_cols])
        del_vals = [row[col] for col in pk_cols]
        cur.execute(f"DELETE FROM {table_name} WHERE {cond}", del_vals)

    now = datetime.now().strftime('%Y-%m-%d %H:%M:%S')
    sql = f"INSERT INTO {table_name} ({col_names}, update_time) VALUES ({placeholders}, %s)"
    for _, row in df.iterrows():
        values = [row[col] for col in cols] + [now]
        cur.execute(sql, values)

    conn.commit()
    cur.close()
    conn.close()
    print(f"✅ {table_name} 写入 {len(df)} 条")

def get_trading_dates(start_date, end_date):
    """获取 start_date 到 end_date 之间的所有交易日（格式 YYYYMMDD）"""
    # 为避免循环请求 trade_cal 太多次，直接请求整个区间
    df = pro.trade_cal(start_date=start_date, end_date=end_date, fields='cal_date,is_open')
    dates = df[df['is_open'] == 1]['cal_date'].tolist()
    return dates
 
def main():
    start = sys.argv[1] if len(sys.argv) > 1 else "20210101"
    end = sys.argv[2] if len(sys.argv) > 2 else datetime.now().strftime("%Y%m%d")
    print(f"📅 补全范围：{start} 至 {end}")

    # 获取交易日列表
    print("⏳ 获取交易日列表...")
    trade_dates = get_trading_dates(start, end)
    if not trade_dates:
        print("❌ 未获取到交易日")
        return
    print(f"✅ 共 {len(trade_dates)} 个交易日")

    total = len(trade_dates)
    for i, date_str in enumerate(trade_dates):
        print(f"处理 {i+1}/{total}: {date_str}")
        try:
            df = pro.daily_basic(
                trade_date=date_str,
                fields='ts_code,trade_date,pe,pe_ttm,pb,ps,total_mv,circ_mv'
            )
            if df.empty:
                print(f"⚠️ {date_str} 无数据")
            else:
                # 格式转换
                df['代码'] = df['ts_code'].str.split('.').str[0]
                df['日期'] = df['trade_date']
                df = df[['代码', '日期', 'pe', 'pe_ttm', 'pb', 'ps', 'total_mv', 'circ_mv']]
                save_to_pg(df, 'daily_basic', ['代码', '日期'])
        except Exception as e:
            print(f"❌ {date_str} 抓取失败: {e}")

        # 每次请求间隔 0.5 秒，避免触发限流
        if i < total - 1:
            time.sleep(0.5)

    print("🎉 补全完成")

if __name__ == '__main__':
    main()