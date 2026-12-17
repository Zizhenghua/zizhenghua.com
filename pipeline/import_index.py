import os

import akshare as ak
import psycopg2
from dotenv import load_dotenv

load_dotenv()

INDEXES = {
    'sh000001': '上证指数',
    'sh000905': '中证500',
    'sh000300': '沪深300',
}

conn = psycopg2.connect(
    host=os.getenv('PG_HOST'),
    port=int(os.getenv('PG_PORT', '5432')),
    dbname=os.getenv('PG_DBNAME'),
    user=os.getenv('PG_USER'),
    password=os.getenv('PG_PASSWORD'),
)
cur = conn.cursor()

for code, name in INDEXES.items():
    try:
        df = ak.stock_zh_index_daily(symbol=code)
    except Exception as e:
        print(f'{code} 拉取失败: {e}')
        continue

    # 先删旧的
    cur.execute('DELETE FROM history WHERE "代码" = %s', (code,))

    for _, row in df.iterrows():
        cur.execute("""
            INSERT INTO history (date, open, close, high, low, volume, turnover, amount, "代码")
            VALUES (%s, %s, %s, %s, %s, %s, 0, 0, %s)
        """, (
            str(row['date']),
            float(row['open']),
            float(row['close']),
            float(row['high']),
            float(row['low']),
            float(row['volume']),
            code
        ))
    print(f'{code} {name} 导入 {len(df)} 行')

conn.commit()
cur.close()
conn.close()
print('全部完成')
