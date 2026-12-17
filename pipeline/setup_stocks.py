#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""
完全自包含脚本：创建 stock_basic 表并导入全市场 A 股列表
自动适应 AKShare 列名变化（中/英文）
用法：python setup_stocks.py
"""

import os
import sys
import pandas as pd
import akshare as ak
from sqlalchemy import create_engine, text
from dotenv import load_dotenv

# 加载 .env 环境变量
load_dotenv()

# 读取数据库配置
PG_HOST = os.getenv('PG_HOST')
PG_PORT = os.getenv('PG_PORT')
PG_DBNAME = os.getenv('PG_DBNAME')
PG_USER = os.getenv('PG_USER')
PG_PASSWORD = os.getenv('PG_PASSWORD')

# 检查环境变量是否齐全
if not all([PG_HOST, PG_PORT, PG_DBNAME, PG_USER, PG_PASSWORD]):
    print("❌ 错误：.env 文件缺失或环境变量不完整。")
    print("请确保 .env 包含以下变量：")
    print("PG_HOST=your_host")
    print("PG_PORT=5432")
    print("PG_DBNAME=your_db")
    print("PG_USER=your_user")
    print("PG_PASSWORD=your_password")
    sys.exit(1)

# 创建数据库引擎
PG_URL = f"postgresql://{PG_USER}:{PG_PASSWORD}@{PG_HOST}:{PG_PORT}/{PG_DBNAME}"
pg_engine = create_engine(
    PG_URL,
    pool_size=5,
    max_overflow=10,
    pool_timeout=10,
    pool_pre_ping=True,
    pool_recycle=3600
)

def create_table():
    """创建 stock_basic 表（若不存在）"""
    with pg_engine.connect() as conn:
        conn.execute(text("""
            CREATE TABLE IF NOT EXISTS stock_basic (
                code VARCHAR(10) PRIMARY KEY,
                name VARCHAR(30) NOT NULL,
                exchange VARCHAR(10),   -- 扩大长度
                market VARCHAR(10),
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            );
        """))
        conn.commit()
        print("✅ 表 stock_basic 已就绪（新建或已存在）")

def import_stocks():
    """从 AKShare 获取全市场 A 股列表并存入 stock_basic"""
    try:
        df = ak.stock_info_a_code_name()
    except Exception as e:
        print(f"❌ AKShare 数据获取失败: {e}")
        sys.exit(1)

    # 自动识别列名（兼容中英文）
    cols = df.columns.tolist()
    if 'code' in cols and 'name' in cols:
        code_col, name_col = 'code', 'name'
    elif '代码' in cols and '名称' in cols:
        code_col, name_col = '代码', '名称'
    else:
        print(f"❌ 未知的列名结构，请检查 AKShare 返回的数据: {cols}")
        sys.exit(1)

    # 统一重命名为 code, name
    df = df.rename(columns={code_col: 'code', name_col: 'name'})

    # 解析交易所和板块
    def parse_market(code):
        if code.startswith(('600','601','603','605','688')):
            return 'SH', '科创板' if code.startswith('688') else '主板'
        elif code.startswith(('000','001','002','003','300')):
            return 'SZ', '创业板' if code.startswith('300') else '主板'
        elif code.startswith(('92','83','87','88')):
            return 'BJ', '北交所'
        else:
            return 'OT', '其他'   # 改为 'OT'，长度2，不会截断

    df['exchange'], df['market'] = zip(*df['code'].apply(parse_market))

    # 批量插入
    with pg_engine.connect() as conn:
        stmt = text("""
            INSERT INTO stock_basic (code, name, exchange, market)
            VALUES (:code, :name, :exchange, :market)
            ON CONFLICT (code) DO UPDATE SET
                name = EXCLUDED.name,
                exchange = EXCLUDED.exchange,
                market = EXCLUDED.market,
                updated_at = CURRENT_TIMESTAMP
        """)
        params = df[['code', 'name', 'exchange', 'market']].to_dict('records')
        conn.execute(stmt, params)
        conn.commit()
        print(f"✅ 成功导入 {len(df)} 只 A 股股票")

def main():
    print("🚀 开始初始化 A 股股票表...")
    create_table()
    import_stocks()
    print("🎉 全部完成！")

if __name__ == "__main__":
    main()