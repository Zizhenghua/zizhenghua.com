#!/usr/bin/env python3
"""
使用 AkShare 抓取全市场 A 股最近 8 期财务指标（季报）
包含盈利能力、运营效率、偿债能力、现金流质量、成长性、股东回报等全面字段
每 3 秒请求一次，支持重试，结果存入 PostgreSQL
自动创建/重建表结构，确保包含所有字段
"""
import akshare as ak
import pandas as pd
import psycopg2
import os
import time
from datetime import datetime
from dotenv import load_dotenv

load_dotenv()

# ---------- 配置 ----------
PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')

# ========== 测试模式 ==========
TEST_MODE = False          # False: 全量；True: 仅测试前 N 只
TEST_LIMIT = 5

# ---------- 字段映射（全部来自您提供的列名） ----------
FIELD_MAP = {
    # 基础盈利指标
    'roe': '净资产收益率(%)',
    'net_profit_margin': '销售净利率(%)',
    'gross_profit_margin': '销售毛利率(%)',
    'debt_to_assets': '资产负债率(%)',
    'revenue': '主营业务利润(元)',          # 元 → 万元（除以10000）
    'net_profit': '扣除非经常性损益后的净利润(元)',  # 元 → 万元
    'eps': '摊薄每股收益(元)',
    'bps': '每股净资产_调整后(元)',
    # 现金流质量
    'operating_cash_per_share': '每股经营性现金流(元)',
    'cash_flow_to_net_profit_ratio': '经营现金净流量与净利润的比率(%)',
    'cash_flow_to_debt_ratio': '经营现金净流量对负债比率(%)',
    'cash_flow_ratio': '现金流量比率(%)',
    # 运营效率
    'total_asset_turnover': '总资产周转率(次)',
    'inventory_turnover': '存货周转率(次)',
    'receivable_turnover': '应收账款周转率(次)',
    'fixed_asset_turnover': '固定资产周转率(次)',
    'current_asset_turnover': '流动资产周转率(次)',
    # 盈利质量
    'operating_profit_margin': '营业利润率(%)',
    'main_business_profit_margin': '主营业务利润率(%)',
    'core_eps': '扣除非经常性损益后的每股收益(元)',
    'cost_profit_margin': '成本费用利润率(%)',
    # 偿债能力
    'current_ratio': '流动比率',
    'quick_ratio': '速动比率',
    'equity_ratio': '股东权益比率(%)',
    'debt_to_equity_ratio': '产权比率(%)',
    'long_term_debt_ratio': '长期负债比率(%)',
    'capital_fix_ratio': '资本固定化比率(%)',
    # 成长性
    'revenue_growth': '主营业务收入增长率(%)',
    'net_profit_growth': '净利润增长率(%)',
    'equity_growth': '净资产增长率(%)',
    'asset_growth': '总资产增长率(%)',
    # 股东回报
    'dividend_payout_ratio': '股息发放率(%)',
    'capital_reserve_per_share': '每股资本公积金(元)',
    'retained_earnings_per_share': '每股未分配利润(元)',
}

def get_conn():
    return psycopg2.connect(
        host=PG_HOST,
        port=PG_PORT,
        dbname=PG_DBNAME,
        user=PG_USER,
        password=PG_PASSWORD
    )

def get_all_a_stocks():
    try:
        df = ak.stock_zh_a_spot_tx()
        codes = df['code'].str.replace('sh', '').str.replace('sz', '').str.replace('bj', '').tolist()
        valid_prefixes = ('600','601','603','605','688','000','001','002','003','300','301','8','4')
        return [c for c in codes if c.startswith(valid_prefixes)]
    except Exception as e:
        print(f"❌ 获取股票列表失败: {e}")
        return []

def save_to_pg(df, table_name, pk_cols):
    if df.empty:
        print("⚠️ 无数据，跳过写入")
        return
    conn = get_conn()
    cur = conn.cursor()
    cols = list(df.columns)
    placeholders = ', '.join(['%s'] * len(cols))
    col_names = ', '.join(cols)

    # ----- 先删除旧表，再创建新表（包含所有字段） -----
    cur.execute(f"DROP TABLE IF EXISTS {table_name} CASCADE")
    create_sql = f'CREATE TABLE {table_name} ('
    for col in cols:
        if col in ['代码', 'end_date']:
            create_sql += f'{col} TEXT, '
        else:
            create_sql += f'{col} REAL, '
    create_sql += 'update_time TEXT'
    if pk_cols:
        create_sql += f', PRIMARY KEY ({", ".join(pk_cols)})'
    create_sql += ')'
    cur.execute(create_sql)
    print(f"✅ 表 {table_name} 已重建（包含 {len(cols)} 个字段）")

    # 删除冲突记录（先删后插）
    for _, row in df.iterrows():
        cond_parts = []
        del_vals = []
        for col in pk_cols:
            if col == 'end_date':
                cond_parts.append(f'{col}::text = %s::text')
            else:
                cond_parts.append(f'{col} = %s')
            del_vals.append(row[col])
        cond = ' AND '.join(cond_parts)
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

def fetch_financial_recent_n(stock_code, n=8, max_retries=3):
    for attempt in range(max_retries):
        try:
            df = ak.stock_financial_analysis_indicator(symbol=stock_code)
            if df.empty:
                return None
            df = df.sort_values('日期', ascending=False)
            latest_n = df.head(n)
            records = []
            for _, row in latest_n.iterrows():
                record = {'代码': stock_code, 'end_date': row['日期']}
                # 遍历映射，提取数据并做单位转换
                for db_col, ak_col in FIELD_MAP.items():
                    val = row.get(ak_col)
                    # 对收入和利润进行单位转换（元→万元）
                    if db_col in ['revenue', 'net_profit'] and val is not None:
                        val = val / 10000
                    record[db_col] = val
                records.append(record)
            return records
        except Exception as e:
            if attempt < max_retries - 1:
                print(f"⚠️ {stock_code} 第 {attempt+1} 次失败，5秒后重试: {e}")
                time.sleep(5)
            else:
                print(f"❌ {stock_code} 最终失败: {e}")
                return None
    return None

if __name__ == '__main__':
    print("="*60)
    print("AkShare 财务指标抓取 (最近8期，含全字段)")
    stock_codes = get_all_a_stocks()
    if not stock_codes:
        print("❌ 未获取到股票列表")
        exit(1)

    if TEST_MODE:
        stock_codes = stock_codes[:TEST_LIMIT]
        print(f"🧪 测试模式：只抓取前 {TEST_LIMIT} 只")
    else:
        print(f"✅ 全量模式：共 {len(stock_codes)} 只股票")

    all_records = []
    total = len(stock_codes)
    for i, code in enumerate(stock_codes):
        print(f"处理 {i+1}/{total}: {code}")
        records = fetch_financial_recent_n(code, n=8)
        if records:
            all_records.extend(records)
        if i < total - 1:
            time.sleep(3)

    if all_records:
        df = pd.DataFrame(all_records)
        print("=" * 60)
        print("📊 数据样本（前5条）:")
        # 显示部分列，避免太宽
        sample_cols = ['代码', 'end_date', 'roe', 'net_profit_margin', 'revenue', 'net_profit', 'eps', 'operating_cash_per_share']
        print(df[sample_cols].head(5).to_string())
        print("=" * 60)
        save_to_pg(df, 'fin_indicator', ['代码', 'end_date'])
        print(f"✅ 共抓取 {len(all_records)} 条记录")
    else:
        print("⚠️ 无数据")
    print("="*60)