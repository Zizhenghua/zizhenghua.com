import akshare as ak
import pandas as pd
import datetime
import time
import os
from dotenv import load_dotenv
from sqlalchemy import create_engine, text

load_dotenv()
PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')
PG_URL = f"postgresql://{PG_USER}:{PG_PASSWORD}@{PG_HOST}:{PG_PORT}/{PG_DBNAME}"
engine = create_engine(PG_URL)

print("⏳ 正在获取全市场股票列表...")
df_codes = ak.stock_zh_a_spot_tx()
if 'code' in df_codes.columns:
    df_codes.rename(columns={'code': '代码', 'name': '名称'}, inplace=True)
df_codes['代码'] = df_codes['代码'].str.replace('sh', '', regex=False)
df_codes['代码'] = df_codes['代码'].str.replace('sz', '', regex=False)
df_codes['代码'] = df_codes['代码'].str.replace('bj', '', regex=False)
df_codes = df_codes[df_codes['代码'].str.startswith(('600','601','603','605','688','000','001','002','003','300','301','8','4'))]
stock_list = df_codes['代码'].tolist()
total = len(stock_list)
print(f"✅ 共获取 {total} 只股票")

def get_latest_date(code):
    with engine.connect() as conn:
        result = conn.execute(text("SELECT MAX(date) FROM history WHERE 代码 = :code"), {'code': code})
        val = result.scalar()
        if val:
            # 假设日期格式为 'YYYY-MM-DD'
            return datetime.datetime.strptime(val, '%Y-%m-%d').date()
        return None

start_time = time.time()
today = datetime.date.today()
for i, code in enumerate(stock_list):
    print(f"处理 {i+1}/{total}: {code}")
    latest = get_latest_date(code)
    if latest is not None and latest >= today:
        print(f"⏩ {code} 已是最新，跳过")
        continue

    if latest is None:
        start_date = "20210101"
    else:
        start_date = (latest + datetime.timedelta(days=1)).strftime("%Y%m%d")

    # 添加交易所前缀
    if code.startswith(('600','601','603','605','688')):
        symbol = 'sh' + code
    elif code.startswith(('000','001','002','003','300','301')):
        symbol = 'sz' + code
    elif code.startswith(('8','4')):
        symbol = 'bj' + code
    else:
        symbol = code

    try:
        end_date = today.strftime("%Y%m%d")
        df = ak.stock_zh_a_hist_tx(symbol=symbol, start_date=start_date, end_date=end_date)
        if not df.empty:
            df.rename(columns={'日期':'date','开盘':'open','收盘':'close','最高':'high','最低':'low','成交量':'volume','成交额':'amount','换手率':'turnover'}, inplace=True)
            df['代码'] = code
            df['date'] = df['date'].astype(str)
            with engine.begin() as conn:
                # 删除该股票在 [start_date, end_date] 范围内的旧数据，避免重复
                conn.execute(text("DELETE FROM history WHERE 代码 = :code AND date >= :start AND date <= :end"),
                             {'code': code, 'start': start_date, 'end': end_date})
            df.to_sql('history', engine, if_exists='append', index=False, method='multi', chunksize=1000)
            print(f"✅ {code} 写入 {len(df)} 条")
        else:
            print(f"⚠️ {code} 无新数据")
    except Exception as e:
        print(f"❌ {code} 错误: {e}")
    time.sleep(1.5)

print(f"🏁 完成，耗时 {(time.time()-start_time)/60:.2f} 分钟")