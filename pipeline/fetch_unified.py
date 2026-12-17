import pqquotation as pqq
import pandas as pd
import redis
import psycopg2
import os
import tushare as ts
from datetime import datetime, timedelta
from dotenv import load_dotenv
import time

load_dotenv()

# ========== 配置 ==========
REDIS_HOST = os.getenv('REDIS_HOST', '127.0.0.1')
REDIS_PORT = int(os.getenv('REDIS_PORT', 6379))
REDIS_PASSWORD = os.getenv('REDIS_PASSWORD', '')
PG_HOST = os.getenv('PG_HOST', '127.0.0.1')
PG_PORT = os.getenv('PG_PORT', '5432')
PG_DBNAME = os.getenv('PG_DBNAME', 'stock_db')
PG_USER = os.getenv('PG_USER', 'stock_user')
PG_PASSWORD = os.getenv('PG_PASSWORD', '')
TUSHARE_TOKEN = os.getenv('TUSHARE_TOKEN')

ts.set_token(TUSHARE_TOKEN)
pro = ts.pro_api()

def safe_float(value, default=0.0):
    if value is None:
        return default
    try:
        return float(value)
    except (ValueError, TypeError):
        return default

# ============================================================
# ① 全市场实时快照 (pqquotation)
# ============================================================
def fetch_market_snapshot():
    print(f"[{datetime.now()}] ① 全市场快照 (pqquotation)...")
    quotation = pqq.use('tencent')
    raw_data = quotation.market_snapshot(prefix=False)
    
    records = []
    for code, fields in raw_data.items():
        turnover = fields.get('换手率', fields.get('turnover', 0))
        vol_ratio = fields.get('量比', fields.get('vol_ratio', 0))
        amplitude = fields.get('振幅', fields.get('amplitude', 0))
        pct_chg = fields.get('涨跌(%)', fields.get('pct_chg', 0))
        
        amount_raw = fields.get('成交额(万)')
        amount = safe_float(amount_raw) if amount_raw is not None else 0.0
        
        market_cap = fields.get('总市值', fields.get('total_mv', 0))
        
        records.append({
            '代码': str(code),
            '名称': str(fields.get('name', '')),
            '最新价': safe_float(fields.get('now')),
            '昨收价': safe_float(fields.get('close')),
            '成交量': safe_float(fields.get('volume')),
            '成交额': amount,
            '换手率': safe_float(turnover),
            '量比': safe_float(vol_ratio),
            '振幅': safe_float(amplitude),
            '总市值': safe_float(market_cap),
            '涨跌幅': safe_float(pct_chg),
        })
    
    df = pd.DataFrame(records)
    print(f"✅ 全市场快照: {len(df)} 条")
    return df

# ============================================================
# ② A股日线RT (Tushare)
# ============================================================
def fetch_a_daily():
    print(f"[{datetime.now()}] ② A股日线RT (Tushare daily)...")
    try:
        today = datetime.now().strftime('%Y%m%d')
        start = (datetime.now() - timedelta(days=7)).strftime('%Y%m%d')
        df = pro.daily(start_date=start, end_date=today, fields='ts_code,trade_date,open,high,low,close,vol,amount')
        if df.empty:
            print("⚠️ A股日线RT 无数据")
            return pd.DataFrame()
        
        latest_date = df['trade_date'].max()
        df = df[df['trade_date'] == latest_date]
        
        df['vol'] = df['vol'] * 100
        df['amount'] = df['amount'] * 1000
        
        df.rename(columns={
            'ts_code': '代码',
            'trade_date': '日期',
            'open': '开盘价',
            'high': '最高价',
            'low': '最低价',
            'close': '收盘价',
            'vol': '成交量',
            'amount': '成交额'
        }, inplace=True)
        print(f"✅ A股日线RT: {len(df)} 条 (日期: {latest_date})")
        return df
    except Exception as e:
        print(f"❌ A股日线RT 拉取失败: {e}")
        return pd.DataFrame()

# ============================================================
# ③ 申万指数实时行情 (Tushare rt_sw_k)
# ============================================================
def fetch_sw_index():
    print(f"[{datetime.now()}] ③ 申万指数 (Tushare rt_sw_k)...")
    try:
        # 一次性拉取全部申万指数实时行情
        df = pro.rt_sw_k()
        if df.empty:
            print("⚠️ 申万指数 无数据")
            return pd.DataFrame()
        
        # 只保留一级行业（801开头，共31个）
        df = df[df['ts_code'].str.startswith('801')]
        
        # 日期字段转为字符串（解决 PostgreSQL 类型问题）
        df['trade_date'] = pd.to_datetime(df['trade_time']).dt.strftime('%Y-%m-%d')
        
        # 字段映射
        df.rename(columns={
            'ts_code': '代码',
            'name': '名称',
            'trade_date': '日期',
            'close': '收盘价',
            'pre_close': '昨收价',
            'high': '最高价',
            'open': '开盘价',
            'low': '最低价',
            'vol': '成交量',
            'amount': '成交额'
        }, inplace=True)
        
        # 🆕 自己算涨跌幅（rt_sw_k 不返回这列）
        df['涨跌幅'] = (df['收盘价'] - df['昨收价']) / df['昨收价'] * 100
        
        # 保留需要写入数据库的字段
        columns_needed = ['代码', '名称', '日期', '收盘价', '昨收价', '最高价', '开盘价', '最低价', '成交量', '成交额', '涨跌幅']
        df = df[columns_needed]
        
        print(f"✅ 申万指数: {len(df)} 条 (日期: {df['日期'].iloc[0]})")
        return df
    except Exception as e:
        print(f"❌ 申万指数 拉取失败: {e}")
        return pd.DataFrame()

# ============================================================
# 写入 Redis
# ============================================================
def save_to_redis(df, key):
    try:
        r = redis.Redis(
            host=REDIS_HOST,
            port=REDIS_PORT,
            password=REDIS_PASSWORD,
            decode_responses=True
        )
        r.set(key, df.to_json(orient='records'), ex=7200)
        print(f"✅ Redis [{key}] 写入成功")
    except Exception as e:
        print(f"❌ Redis [{key}] 写入失败: {e}")

# ============================================================
# 写入 PostgreSQL
# ============================================================
def save_to_pg(df, table_name, pk_cols=None):
    if df.empty:
        print(f"⚠️ {table_name} 无数据，跳过写入")
        return
    
    try:
        conn = psycopg2.connect(
            host=PG_HOST,
            port=PG_PORT,
            dbname=PG_DBNAME,
            user=PG_USER,
            password=PG_PASSWORD
        )
        cur = conn.cursor()
        
        cols = list(df.columns)
        placeholders = ', '.join(['%s'] * len(cols))
        col_names = ', '.join(cols)
        
        create_sql = f'CREATE TABLE IF NOT EXISTS {table_name} ('
        for col in cols:
            if col in ['代码', '名称', '日期']:
                create_sql += f'{col} TEXT, '
            else:
                create_sql += f'{col} REAL, '
        create_sql += 'update_time TEXT'
        if pk_cols:
            create_sql += f', PRIMARY KEY ({", ".join(pk_cols)})'
        create_sql += ')'
        cur.execute(create_sql)
        
        if '日期' in df.columns:
            dates = df['日期'].unique()
            placeholders_del = ','.join(['%s'] * len(dates))
            cur.execute(f"DELETE FROM {table_name} WHERE 日期 IN ({placeholders_del})", tuple(dates))
        else:
            cur.execute(f'DELETE FROM {table_name}')
        
        now = datetime.now().strftime('%Y-%m-%d %H:%M:%S')
        data_tuples = []
        for _, row in df.iterrows():
            values = []
            for col in cols:
                val = row[col]
                if isinstance(val, float) and pd.isna(val):
                    val = 0.0
                values.append(val)
            values.append(now)
            data_tuples.append(tuple(values))
        
        sql = f'INSERT INTO {table_name} ({col_names}, update_time) VALUES ({placeholders}, %s)'
        cur.executemany(sql, data_tuples)
        
        conn.commit()
        conn.close()
        print(f"✅ PostgreSQL [{table_name}] 写入成功 ({len(df)} 条)")
    except Exception as e:
        print(f"❌ PostgreSQL [{table_name}] 写入失败: {e}")

# ============================================================
# 主流程
# ============================================================
if __name__ == '__main__':
    print("=" * 60)
    print("统一数据抓取开始（免费快照 + Tushare 付费接口）")
    print("=" * 60)
    
    # 1. 实时快照
    df_snapshot = fetch_market_snapshot()
    if not df_snapshot.empty:
        save_to_redis(df_snapshot, 'market_realtime_data')
        save_to_pg(df_snapshot, 'realtime', pk_cols=['代码'])
    
    time.sleep(2)
    
    # 2. A股日线
    df_daily = fetch_a_daily()
    if not df_daily.empty:
        save_to_pg(df_daily, 'a_daily_rt', pk_cols=['代码', '日期'])
    
    time.sleep(2)
    
    # 3. 申万指数
    df_sw = fetch_sw_index()
    if not df_sw.empty:
        save_to_pg(df_sw, 'sw_index_daily', pk_cols=['代码', '日期'])
    
    print("=" * 60)
    print("统一数据抓取完成")
    print("=" * 60)