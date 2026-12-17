#!/usr/bin/env python3
"""
使用 Tushare daily_basic 接口抓取全市场 A 股每日估值数据
（PE、PB、PS、总市值、流通市值等）
数据更新时间：每日 17:00~19:00，建议在 19:00 后运行
"""
import tushare as ts
import pandas as pd
import psycopg2
import os
import sys
from datetime import datetime, timedelta
from dotenv import load_dotenv

# 加载环境变量
load_dotenv()

# ---------- 配置 ----------
PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')
TUSHARE_TOKEN = os.getenv('TUSHARE_TOKEN')

if not TUSHARE_TOKEN:
    print("❌ 错误：未找到 TUSHARE_TOKEN，请检查 .env 文件")
    sys.exit(1)

ts.set_token(TUSHARE_TOKEN)
pro = ts.pro_api()

def get_conn():
    """获取 PostgreSQL 连接"""
    return psycopg2.connect(
        host=PG_HOST,
        port=PG_PORT,
        dbname=PG_DBNAME,
        user=PG_USER,
        password=PG_PASSWORD
    )

def save_to_pg(df, table_name, pk_cols):
    """
    将 DataFrame 保存到 PostgreSQL，使用主键冲突处理（先删后插）
    """
    if df.empty:
        print("⚠️ 无数据，跳过写入")
        return

    conn = get_conn()
    cur = conn.cursor()
    cols = list(df.columns)
    placeholders = ', '.join(['%s'] * len(cols))
    col_names = ', '.join(cols)

    # 建表（如果不存在）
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

    # 先删除待插入记录（避免主键冲突）
    for _, row in df.iterrows():
        cond = ' AND '.join([f'{col} = %s' for col in pk_cols])
        del_vals = [row[col] for col in pk_cols]
        cur.execute(f"DELETE FROM {table_name} WHERE {cond}", del_vals)

    # 插入新记录
    now = datetime.now().strftime('%Y-%m-%d %H:%M:%S')
    sql = f"INSERT INTO {table_name} ({col_names}, update_time) VALUES ({placeholders}, %s)"
    for _, row in df.iterrows():
        values = [row[col] for col in cols] + [now]
        cur.execute(sql, values)

    conn.commit()
    cur.close()
    conn.close()
    print(f"✅ {table_name} 写入 {len(df)} 条记录")

def get_last_trading_day(date_str=None):
    """
    获取 date_str 当天或之前最近的一个交易日
    使用 Tushare trade_cal 接口
    """
    if date_str is None:
        date_str = datetime.now().strftime('%Y%m%d')

    base = datetime.strptime(date_str, '%Y%m%d')
    start_str = (base - timedelta(days=30)).strftime('%Y%m%d')

    df = pro.trade_cal(
        start_date=start_str,
        end_date=date_str,
        fields='cal_date,is_open'
    )
    df = df[df['is_open'] == 1]

    if df.empty:
        return (base - timedelta(days=1)).strftime('%Y%m%d')

    # trade_cal 的返回顺序不保证，直接取区间内最大的交易日
    return df['cal_date'].max()

def fetch_daily_basic(trade_date=None):
    """
    抓取指定日期的全市场每日估值，默认抓取最近一个交易日
    """
    if trade_date is None:
        trade_date = get_last_trading_day()

    print(f"[{datetime.now()}] 开始抓取每日估值，日期: {trade_date}")

    try:
        # 一次性获取全市场数据（最多返回6000条，够用了）
        df = pro.daily_basic(
            trade_date=trade_date,
            fields='ts_code,trade_date,pe,pe_ttm,pb,ps,total_mv,circ_mv'
        )
        if df.empty:
            print("⚠️ 无估值数据，可能当日无交易或数据未更新")
            return pd.DataFrame()

        # 处理数据格式
        df['代码'] = df['ts_code'].str.split('.').str[0]
        df['日期'] = df['trade_date']
        # 选择需要的列
        df = df[['代码', '日期', 'pe', 'pe_ttm', 'pb', 'ps', 'total_mv', 'circ_mv']]

        print(f"✅ 成功抓取 {len(df)} 条估值数据")
        return df

    except Exception as e:
        print(f"❌ 每日估值抓取失败: {e}")
        return pd.DataFrame()

if __name__ == '__main__':
    print("=" * 60)
    print("Tushare 每日估值抓取 (全市场)")
    print("=" * 60)

    # 获取最近交易日数据
    df = fetch_daily_basic()
    if not df.empty:
        save_to_pg(df, 'daily_basic', ['代码', '日期'])
    else:
        print("⚠️ 未获取到数据，请检查网络或 Tushare 积分状态")

    print("=" * 60)
    print("任务完成")
    print("=" * 60)