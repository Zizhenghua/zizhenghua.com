# pipeline

A 股行情、估值、复权因子、涨跌停价和财务数据采集管道。

## 文件

| 文件 | 作用 |
|---|---|
| `fetch_unified.py` | 实时快照、交易日行情、行业指数 |
| `fetch_daily_basic.py` | 每日估值 |
| `backfill_daily_basic.py` | 每日估值补跑 |
| `fetch_adj_factor.py` | 复权因子 |
| `fetch_stk_limit.py` | 涨跌停价 |
| `fetch_financial_akshare.py` | 财务指标 |
| `setup_stocks.py` | 股票基础信息 |
| `update_history_pg.py` | 历史日线更新 |
| `import_index.py` | 指数行情导入 |
| `check_log.sh` | 采集日志检查 |
| `utils.py` | 公共工具 |

## 环境

Python 3.12。

```bash
python3.12 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
```

然后填写 `.env` 中的数据库、Redis、Tushare、DingTalk 和认证服务配置。

## 运行

```bash
python fetch_unified.py
python fetch_daily_basic.py
python fetch_adj_factor.py
python fetch_stk_limit.py
python fetch_financial_akshare.py
python setup_stocks.py
python update_history_pg.py
```

## 数据口径

- `history` 保存不复权原始价；
- 回测阶段再根据 `adj_factor` 计算前复权价；
- `stk_limit` 用于涨跌停判断；
- `daily_basic` 的日期在 API 层转换为 `YYYY-MM-DD`。

## 定时任务

调度参考 `cron.example`。`check_log.sh` 需要可执行权限。

## 注意

- `.env`、日志、数据库文件和备份文件不提交到仓库；
- 依赖外部 Tushare、腾讯行情、PostgreSQL、Redis 和阿里云短信服务；
- 采集失败时检查对应日志和上游接口权限。
