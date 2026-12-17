# DEVELOPER.md

> 量化复盘平台 · 开发者文档
>
> 最后更新：2026-12-17
>
> 面向接手项目的开发者，覆盖架构、本地启动、数据库、API 规范、限流、部署、运维和排障。
>
> 本文档以当前代码和生产环境为准；涉及 IP、端口、配额、部署方式变更时，请同步更新。

---

## 目录

- [1. 项目概览](#1-项目概览)
- [2. 技术栈](#2-技术栈)
- [3. 系统架构](#3-系统架构)
- [4. 目录结构](#4-目录结构)
- [5. 本地启动](#5-本地启动)
- [6. 数据库](#6-数据库)
- [7. API 设计规范](#7-api-设计规范)
- [8. 限流与配额](#8-限流与配额)
- [9. 部署流程](#9-部署流程)
- [10. 监控与运维](#10-监控与运维)
- [11. 常见问题](#11-常见问题)
- [12. 代码规范](#12-代码规范)
- [附录：环境变量清单](#附录环境变量清单)

---

## 1. 项目概览

**量化复盘平台**：A 股行情、财务、行业、因子数据 API + Web 界面 + 策略回测。

### 核心功能

| 模块 | 说明 |
|---|---|
| 行情 | 历史日线、实时快照、涨跌榜、异动榜 |
| 财务 | ROE、净利率、资产负债率、财务历史 |
| 行业 | 申万一级行业指数 |
| 多因子 | 综合排名（量比、换手、ROE 等） |
| 回测 | 单股、多股，多策略组合、大盘过滤、参数寻优 |
| AI / Agent | DeepSeek 代码生成、Agent 工具调用 |
| 用户 | 注册、登录、API Key、自选股、回测历史 |
| 管理 | 用户管理、API Key 管理、用量统计 |

### 生产地址

| 项目 | 地址 |
|---|---|
| 前端 | https://zizhenghua.com |
| API | https://zizhenghua.com/api |
| Swagger | https://zizhenghua.com/swagger-ui.html |

### 回测口径

- `history` 保存**不复权原始价**，股票数据由腾讯数据源采集。
- 回测加载 `adj_factor`，以回测区间最后一个交易日为基准计算**前复权价**：

```text
前复权价 = 原始价 × 当日复权因子 ÷ 基准日复权因子
```

- 涨跌停判断使用 `stk_limit` 的 `up_limit` / `down_limit`，并与原始开盘价比较。
- 大盘指数和基准指数不参与复权。
- 缺少复权因子的股票会报错并写日志，不会静默使用原始价；缺少涨跌停价时回退到旧的涨跌幅估算。
- 回测接口的 JSON 结构不变，但交易记录和指标使用前复权口径。
- 当前回测没有额外的时间跨度、股票数量或策略数量硬限制；参数寻优当前最多 `10000` 组，单组合超时 `30s`。

---

## 2. 技术栈

### 后端

| 技术 | 版本 | 说明 |
|---|---|---|
| Java | 17 | LTS |
| Spring Boot | 3.3.4 | Web + JPA + Validation |
| PostgreSQL | 16 | 主数据库 |
| Redis | 7.0.15 | 缓存 + 配额统计 |
| Flyway | Spring Boot 管理 | 数据库迁移 |
| SpringDoc | 2.6.0 | OpenAPI / Swagger |
| Caffeine | Spring Boot 管理 | 本地限流缓存 |
| JJWT | 0.12.6 | JWT 认证 |
| Maven | 3.8+ | 构建工具 |

### 前端

| 技术 | 版本 | 说明 |
|---|---|---|
| Vue | 3.4.x | Composition API |
| Vite | 5.x | 构建 |
| Element Plus | 2.5.x | UI 组件 |
| ECharts | 5.5.x | 图表 |
| Pinia | 2.3.x | 状态管理 |
| Axios | 1.6.x | HTTP |

前端要求 Node.js 18+，依赖安装可使用 `pnpm` 或 `npm`。

---

## 3. 系统架构

### 3.1 部署拓扑

```text
浏览器 / API 客户端
        │
        ▼
┌──────────────────────────────┐
│ Nginx  :80 / :443            │
│ 应用服务器 <APP_PUBLIC_IP>   │
└──────────────┬───────────────┘
               │
       ┌───────┴───────────────┐
       ▼                       ▼
┌───────────────┐       ┌────────────────────┐
│ 前端静态文件  │       │ Spring Boot :8080  │
│ /var/www/     │       │ /opt/quant-backend │
│ quant-frontend│       │ systemd            │
└───────────────┘       └─────────┬──────────┘
                                  │
                    ┌─────────────┴──────────────┐
                    ▼                            ▼
          ┌──────────────────┐        ┌────────────────────┐
          │ PostgreSQL       │        │ Redis              │
          │ <DB_PRIVATE_IP>  │        │ <REDIS_HOST>       │
          │ :5432 stock_db   │        │ :6379              │
          └──────────────────┘        │ 缓存服务器         │
                                      └────────────────────┘
```

### 3.2 服务器清单

| 名称 | 公网 IP | 内网 IP | 用途 |
|---|---|---|---|
| <APP_SERVER> | <APP_PUBLIC_IP> | <APP_PRIVATE_IP> | 应用服务、Nginx、历史行情采集 |
| <DB_SERVER> | <DB_PUBLIC_IP> | <DB_PRIVATE_IP> | PostgreSQL、AKShare 数据采集 |
| <CACHE_SERVER> | <CACHE_PUBLIC_IP> | <REDIS_HOST> | Redis、Uptime Kuma、VS Code Remote/Copilot |

### 3.3 请求链路

```text
浏览器 / API 客户端
        │
        ▼
Nginx :443
        │
        ├── / → 前端静态文件
        ├── /api/* → Spring Boot :8080
        ├── /swagger-ui/* → Spring Boot :8080（IP 白名单）
        └── /actuator/health → Spring Boot :8080（仅内网）
        │
        ▼
RateLimitFilter（@Order(1)）
        │  只对 /api/auth/* 限流：10 次/分钟
        ▼
ApiKeyAuthFilter（@Order(2)）
        │  处理 /api/* 鉴权和双维度限流
        ▼
Controller → Service → Repository → PostgreSQL
                                   └── Redis 缓存
```

### 3.4 关键运行参数

| 项目 | 当前配置 |
|---|---|
| Spring Boot 端口 | 8080 |
| 生产 Hikari 连接池 | maximum-pool-size=20，minimum-idle=5 |
| backtestExecutor | core=4，max=8，queue=100，CallerRunsPolicy |
| autoTuneExecutor | core=1，max=2，queue=50，CallerRunsPolicy |
| 参数寻优组合上限 | 10000 |
| 单参数组合超时 | 30 秒 |
| 单次接口返回行数 | 最大 6000 行 |
| JWT access token | 默认 1 小时 |
| JWT refresh token | 默认 30 天 |
| Redis 缓存 TTL | 300 秒 |

### 3.5 缓存服务器说明

缓存服务器 `<CACHE_PUBLIC_IP>` 资源较小（约 2 vCPU / 1.6 GiB），除 Redis 外还运行 Uptime Kuma 和 VS Code Remote/Copilot。

- Redis 7.0.15，由 systemd 管理，不是 Docker 容器。
- Redis 监听 `0.0.0.0 -::1`，`protected-mode yes`，已配置 `requirepass`。
- `maxmemory=256mb`，`maxmemory-policy=noeviction`。
- AOF 关闭，RDB 使用默认规则。
- 6379 已通过安全组限制来源为应用服务器内网 IP `<APP_PRIVATE_IP>`。
- 已增加 2 GB `/swapfile`，`vm.overcommit_memory=1` 持久化到 `/etc/sysctl.d/99-quant-memory.conf`。
- 已部署 `quant-memory-guard.timer`，每 30 秒检查一次；当 `MemAvailable < 384MiB` 连续 2 次时，只终止 `/root/.vscode-server/` 和 `copilot-runtime` 相关进程，5 分钟冷却；日志在 `/var/log/quant/memory-guard.log`。
- Uptime Kuma 和 Redis 在同一台机器上，监控存在同机盲区；统一日志采集尚未落地。

---

## 4. 目录结构

### 后端

```text
quant-backend/
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/org/example/
│   │   │   ├── QuantBackendApplication.java
│   │   │   ├── config/
│   │   │   │   ├── AsyncConfig.java
│   │   │   │   ├── CacheConfig.java
│   │   │   │   ├── RedisConfig.java
│   │   │   │   ├── CorsConfig.java
│   │   │   │   ├── GlobalExceptionHandler.java
│   │   │   │   ├── JacksonConfig.java
│   │   │   │   ├── OpenApiConfig.java
│   │   │   │   ├── RateLimitFilter.java
│   │   │   │   ├── ApiKeyAuthFilter.java
│   │   │   │   └── SensitiveDataConverter.java
│   │   │   ├── controller/          # 20 个 Controller
│   │   │   ├── service/
│   │   │   │   ├── backtest/
│   │   │   │   │   ├── MultiBacktestEngine.java
│   │   │   │   │   ├── SignalGenerator.java
│   │   │   │   │   ├── TechnicalIndicators.java
│   │   │   │   │   ├── TradeSimulator.java
│   │   │   │   │   └── Bar.java
│   │   │   │   ├── AdminService.java
│   │   │   │   ├── ApiKeyService.java
│   │   │   │   ├── ApiUsageService.java
│   │   │   │   ├── AutoTuneService.java
│   │   │   │   ├── MultiFactorService.java
│   │   │   │   ├── ParameterOptimizer.java
│   │   │   │   └── ScheduledTaskService.java
│   │   │   ├── dto/                 # 请求 / 响应 DTO
│   │   │   ├── model/               # JPA 实体
│   │   │   ├── repository/          # Spring Data JPA
│   │   │   ├── enums/
│   │   │   │   └── StrategyType.java
│   │   │   ├── exception/
│   │   │   │   └── UnauthorizedException.java
│   │   │   └── util/
│   │   │       ├── CurrentUserUtil.java
│   │   │       ├── JwtUtil.java
│   │   │       ├── SmsCodeStore.java
│   │   │       └── DtoConverter.java
│   │   └── resources/
│   │       ├── application.properties
│   │       ├── application-prod.yml
│   │       ├── logback-spring.xml
│   │       └── db/migration/
│   │           ├── V1__baseline.sql
│   │           └── V2__add_login_lockout.sql
│   └── test/
│       ├── java/org/example/
│       │   ├── controller/
│       │   └── service/backtest/
│       └── resources/application-test.yml
└── target/
    └── quant-backend-0.0.1-SNAPSHOT.jar
```

### 前端

```text
quant-frontend/
├── package.json
├── vite.config.js
└── src/
    ├── main.js
    ├── App.vue
    ├── api/index.js
    ├── router/index.js
    ├── store/
    │   ├── user.js
    │   └── app.js
    ├── composables/
    │   ├── useBacktest.js
    │   └── useStockFilter.js
    ├── utils/
    │   ├── cache.js
    │   ├── echarts.js
    │   ├── format.js
    │   └── technicalIndicators.js
    ├── components/
    │   ├── Backtest/
    │   ├── MarketOverview/
    │   ├── SectorIndex/
    │   ├── StockDetail/
    │   └── StockFilter/
    ├── views/
    │   ├── MarketOverview.vue
    │   ├── SectorIndex.vue
    │   ├── StockDetail.vue
    │   ├── StockFilter.vue
    │   ├── Backtest.vue
    │   ├── BacktestHistory.vue
    │   ├── Watchlist.vue
    │   ├── Profile.vue
    │   ├── Admin.vue
    │   ├── Login.vue
    │   ├── Register.vue
    │   ├── ResetPassword.vue
    │   ├── UserAgreement.vue
    │   └── PrivacyPolicy.vue
    └── styles/
        ├── global.css
        ├── themes.css
        └── components/
```

---

## 5. 本地启动

### 5.1 前置依赖

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 17 | `java -version` |
| Maven | 3.8+ | `mvn -version` |
| Node.js | 18+ | `node -v` |
| pnpm / npm | 最新 | 前端依赖管理 |
| PostgreSQL | 16 | 本地或远程，通过 SSH 隧道 |
| Redis | 7 | 可选；本地默认使用 Caffeine |

### 5.2 后端启动

```powershell
cd D:\workspace\quant-backend

# 方式一：本地数据库
$env:DB_USER = "stock_user"
$env:DB_PASSWORD = "your_password"
$env:JWT_SECRET = "your-32-char-secret-key-here"
mvn spring-boot:run

# 方式二：prod profile（需要完整的生产环境变量）
$env:SPRING_PROFILES_ACTIVE = "prod"
mvn spring-boot:run
```

访问：

```text
http://localhost:8080/swagger-ui.html
```

说明：

- 默认 profile 使用 `127.0.0.1:5432/stock_db` 和 Caffeine 本地缓存。
- `application.properties` 里有开发默认值，生产环境必须通过 `/opt/quant-backend/.env` 覆盖。
- 当前 `pom.xml` 没有引入 `spring-boot-starter-actuator`，`/actuator/health` 实际不存在；需要健康检查时必须先增加 actuator 依赖。

### 5.3 前端启动

```powershell
cd D:\workspace\quant-frontend

pnpm install
pnpm dev
```

或：

```powershell
npm install
npm run dev
```

访问：

```text
http://localhost:5173/
```

`vite.config.js` 已将 `/api` 代理到 `http://localhost:8080`。

### 5.4 连接远程数据库

```powershell
# 保持该窗口开启
ssh -L 5432:127.0.0.1:5432 root@<DB_PUBLIC_IP> -N
```

另开一个窗口启动后端：

```powershell
cd D:\workspace\quant-backend
mvn spring-boot:run
```

隧道断开后，本地数据库连接会失败。

---

## 6. 数据库

### 6.1 连接信息

| 项目 | 值 |
|---|---|
| 内网地址 | <DB_PRIVATE_IP> |
| 公网地址 | <DB_PUBLIC_IP>（使用 SSH 隧道） |
| 端口 | 5432 |
| 数据库 | stock_db |
| 应用用户 | stock_user |
| 测试库 | quant_test |

当地开发可使用 `application-test.yml` 连接测试库 `quant_test`；相关集成测试标记为 `@Disabled`，需要测试库时单独启用。

### 6.2 核心表

行数为约值，统计日期 2026-12-17。

| 表 | 行数 | 说明 |
|---|---:|---|
| history | 697 万 | 历史日线；腾讯不复权原始价；2021 年起为股票，更早包含指数 |
| daily_basic | 737 万 | 每日估值：PE/PB/PS/总市值/流通市值；Tushare |
| adj_factor | 741 万 | 复权因子；Tushare；2021-01-04 起 |
| stk_limit | 748 万 | 每日涨停/跌停价；Tushare；2021-01-04 起 |
| a_daily_rt | 48.9 万 | 每日 A 股原始行情；约 88 个交易日 |
| fin_indicator | 4.2 万 | 财务指标 |
| realtime | 5516 | 实时快照；腾讯 |
| stock_basic | 5586 | 股票基础信息 |
| sw_index_daily | 6300 | 申万行业指数；当前只到 2026-09-30 |
| users | — | 用户 |
| api_keys | — | API Key |
| user_stocks | — | 自选股 |
| backtest_history | — | 回测记录 |

### 6.3 遗留表

| 表 | 说明 |
|---|---|
| api_usage | 用量统计已走 Redis，这张表废弃 |
| user_filters | 可能是旧的筛选条件 |
| pgbench_* | pgbench 压测表 |

### 6.4 索引现状

| 表 | 索引 |
|---|---|
| history | `history_pkey ("代码", date)`，以及旧普通索引 `idx_history_code_date ("代码", date)`（可评估删除） |
| daily_basic | `daily_basic_pkey ("代码", "日期")` |
| adj_factor | `adj_factor_pkey (code, trade_date)` + `idx_adj_factor_trade_date (trade_date)` |
| stk_limit | `stk_limit_pkey (code, trade_date)` + `idx_stk_limit_trade_date (trade_date)` |
| a_daily_rt | `a_daily_rt_pkey ("代码", "日期")` |
| fin_indicator | `fin_indicator_pkey ("代码", end_date)` |
| realtime | `realtime_pkey ("代码")` |
| stock_basic | `stock_basic_pkey (code)` |
| sw_index_daily | `sw_index_daily_pkey ("代码", "日期")` |
| users | `users_pkey (id)` + `users_phone_key (phone)` |
| api_keys | `api_keys_pkey (id)` + `api_keys_api_key_key (api_key)` + `idx_api_keys_user (user_id)` |
| user_stocks | `user_stocks_user_id_stock_code_key (user_id, stock_code)` |
| backtest_history | `idx_backtest_user_time (user_id, created_at DESC)` |

### 6.5 常用 SQL

```sql
-- 最新数据日期
SELECT MAX(date) FROM history;
SELECT MAX(update_time) FROM realtime;
SELECT MAX(trade_date) FROM adj_factor;
SELECT MAX(trade_date) FROM stk_limit;

-- 某只股票
SELECT * FROM history WHERE "代码" = '600519' ORDER BY date DESC LIMIT 10;

-- 表大小
SELECT
    pg_size_pretty(pg_total_relation_size('history')) AS total,
    pg_size_pretty(pg_relation_size('history')) AS table_size,
    pg_size_pretty(pg_indexes_size('history')) AS index_size;

-- 当前连接数
SELECT count(*) FROM pg_stat_activity WHERE datname = 'stock_db';

-- 慢查询（需要 pg_stat_statements）
SELECT query, calls, mean_time
FROM pg_stat_statements
ORDER BY mean_time DESC
LIMIT 10;
```

### 6.6 数据来源

| 数据 | 来源 | 说明 |
|---|---|---|
| history | 腾讯 `ak.stock_zh_a_hist_tx` | 未传 `adjust`，保存不复权原始价 |
| daily_basic | Tushare `daily_basic` | 每日估值 |
| adj_factor | Tushare `adj_factor` | 复权因子 |
| stk_limit | Tushare `stk_limit` | 每日涨跌停价 |
| fin_indicator | AKShare / 财务接口 | 财务指标 |
| realtime | 腾讯快照 | 实时快照 |

字段格式注意：

- `adj_factor.trade_date`、`stk_limit.trade_date` 为 `YYYY-MM-DD`，与 `history.date` 对齐。
- `daily_basic.日期` 为 `YYYYMMDD`。
- `fin_indicator.end_date` 为 `YYYY-MM-DD`。

### 6.7 定时任务

#### 数据库服务器 <DB_PUBLIC_IP> 的 crontab

| 时间 | 脚本 | 作用 | 日志 |
|---|---|---|---|
| 工作日 09:35、10:30、11:30、14:00、15:00、15:30 | `fetch_unified.py` | `realtime`、`a_daily_rt`、`sw_index_daily` | `/root/AKShare/update.log` |
| 工作日 09:45 | `fetch_adj_factor.py` | `adj_factor` | `/var/log/adj_factor.log` |
| 工作日 09:50 | `fetch_stk_limit.py` | `stk_limit` | `/var/log/stk_limit.log` |
| 每天 17:00 | `check_log.sh` | 日志检查 | `/var/log/stock_fetch_check.log` |
| 工作日 19:30 | `fetch_daily_basic.py` | `daily_basic` | `/var/log/daily_basic.log` |
| 每月 1 日 01:00 | `setup_stocks.py` | `stock_basic` | `/var/log/setup_stocks.log` |
| 每月 1 日 02:00 | `fetch_financial_akshare.py` | `fin_indicator` | `/var/log/fin_indicator.log` |

#### 应用服务器 <APP_PUBLIC_IP>

- 工作日 16:30：`/var/www/AKShare/update_history_pg.py` 更新 `history`，日志 `/var/log/history_update.log`。
- 数据脚本使用独立环境文件：数据库服务器 `/root/AKShare/.env`，应用服务器 `/var/www/AKShare/.env`。

#### Java 后端定时任务

| 时间 | 任务 |
|---|---|
| 工作日 09:40 | 钉钉推送自选股汇总 |
| 工作日 15:40 | 钉钉推送每日市场观察汇总 |

### 6.8 数据已知问题

- `fetch_unified.py` 中的 `sw_index_daily`（Tushare `rt_sw_k`）因接口权限不足一直失败，行业指数数据只到 2026-09-30；需要续权限或改用 AKShare 申万接口。
- `check_log.sh` 监控的日志路径与实际采集日志路径不一致，可能漏报。
- `history` 最新一天在 16:30 时可能数据不全，需要后续补跑或调整更新时间。
- `daily_basic` 日期选择问题已修复：`trade_cal` 返回顺序不能假设，应取 `cal_date` 最大值。

---

## 7. API 设计规范

### 7.1 统一响应格式

成功：

```json
{
  "success": true,
  "message": "ok",
  "data": {}
}
```

失败：

```json
{
  "success": false,
  "message": "参数错误",
  "data": null
}
```

### 7.2 HTTP 状态码

| 状态码 | 场景 |
|---|---|
| 200 | 请求成功；部分历史接口可能返回业务失败但 HTTP 200 |
| 400 | 参数错误 / 业务规则不满足 |
| 401 | 未登录 / JWT 无效 / API Key 无效 |
| 429 | 限流 / 配额用完 |
| 500 | 服务器内部错误 |

### 7.3 单位约定

| 字段 | 单位 |
|---|---|
| 价格 | 元 |
| 成交量 | 股 |
| 成交额 | 元 |
| 市值 | 亿元 |
| 换手率 | 百分数（`0.61` 表示 `0.61%`） |
| 涨跌幅 | 百分数 |
| 财务金额 | 万元 |
| 每股指标 | 元 |

数据库原始单位可能不同，由 `DtoConverter` 在 API 层转换。

### 7.4 日期格式

对外统一使用 `YYYY-MM-DD`。

数据库原始格式：

| 字段 | 格式 |
|---|---|
| history.date | YYYY-MM-DD |
| daily_basic.日期 | YYYYMMDD |
| adj_factor.trade_date | YYYY-MM-DD |
| stk_limit.trade_date | YYYY-MM-DD |
| fin_indicator.end_date | YYYY-MM-DD |

### 7.5 分页

`/api/backtest-history/list`：

```json
{
  "success": true,
  "message": "ok",
  "data": {
    "items": [],
    "total": 100,
    "page": 1,
    "size": 20,
    "totalPages": 5
  }
}
```

每页最多 100 条。其他列表接口通常返回数组，并有各自的 limit 上限。

---

## 8. 限流与配额

### 8.1 双维度限流

| 身份 | 请求次数/分钟 | 返回行数/分钟 | 日 / 月配额 |
|---|---:|---:|---|
| 匿名 | 10 | 10,000 | 无 |
| 登录用户（JWT） | 300 | 600,000 | 无 |
| API Key | 300 | 600,000 | 默认 1,000/天，10,000/月 |
| X-Free-Skill | 30 | 20,000 | 无 |

说明：

- `X-Free-Skill: true` 是独立免费通道，不依赖 API Key。
- `/api/auth/*` 由 `RateLimitFilter` 额外限制为 10 次/分钟。
- `/api/ai/*`、`/api/agent/*` 不套用上述数据接口双维度限流，而使用各自每日次数限制。

### 8.2 AI / Agent 每日次数

| 接口 | 匿名 | 注册/登录用户 |
|---|---:|---:|
| AI 代码生成 | 30 次/天 | 100 次/天 |
| Agent 工具 | 10 次/天 | 50 次/天 |

### 8.3 单次上限

| 类型 | 上限 |
|---|---:|
| 单次返回行数 | 6000 行 |
| `/stock/detail` 日期范围 | 最多 10 年 |
| `/backtest-history/list` 分页 | 每页最多 100 条 |
| 参数寻优组合数 | 最多 10000 组 |

### 8.4 实现位置

- `RateLimitFilter`（`@Order(1)`）：只对 `/api/auth/*` 限流，10 次/分钟，Caffeine 本地缓存。
- `ApiKeyAuthFilter`（`@Order(2)`）：处理 `/api/*` 鉴权、API Key 配额和双维度限流。
- 公开路径：`/api/auth/`、`/api/stock-basic/`、`/actuator/health`。
- 限流 key：
  - 匿名：`anon:{ip}`
  - JWT：`jwt:{ip}`
  - API Key：`key:{apiKey}`
  - 免费 Skill：`free_skill:{ip}`

### 8.5 可信代理

默认不信任 `X-Forwarded-For`，防止伪造 IP 绕过限流。经过 Nginx 时必须配置可信代理，否则所有请求都会按 Nginx 的地址计入限流：

```text
TRUSTED_PROXIES=127.0.0.1
```

生产日志中应能看到：

```text
[RateLimit] 可信代理已配置：[127.0.0.1]
```

### 8.6 超限响应

HTTP 429：

```json
{
  "success": false,
  "message": "请求过于频繁（11/10 次/分钟），请稍后再试",
  "data": null
}
```

### 8.7 多实例注意事项

当前限流使用 Caffeine 单机内存，多实例部署时各实例计数独立。需要多实例时改为 Nginx `limit_req` 或 Redis 限流。

### 8.8 未来扩展

接支付后可按套餐分级：

- 免费版：同当前
- 专业版：1000 次/分钟，100 万行/分钟，10,000 次/天
- 企业版：定制

改动位置：`ApiKeyAuthFilter` 中的 `ANON_REQ_LIMIT` / `USER_REQ_LIMIT` 等常量，或改为从 `api_keys` 表读取。

---

## 9. 部署流程

### 9.1 后端构建与发布

```powershell
# 本地测试
cd D:\workspace\quant-backend
mvn test

# 打包（部署时可跳过测试）
mvn -DskipTests clean package

# 备份服务器旧 jar
ssh -p <SSH_PORT> root@<APP_PUBLIC_IP> 'cp /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar.bak.$(date +%Y%m%d%H%M%S)'

# 上传 jar
scp -P <SSH_PORT> target\quant-backend-0.0.1-SNAPSHOT.jar root@<APP_PUBLIC_IP>:/opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar

# 重启
ssh -p <SSH_PORT> root@<APP_PUBLIC_IP> "systemctl restart quant-backend"

# 查看状态和日志
ssh -p <SSH_PORT> root@<APP_PUBLIC_IP> "systemctl is-active quant-backend; sleep 25; tail -n 40 /opt/quant-backend/logs/quant-backend.log"
```

### 9.2 前端构建与发布

```powershell
cd D:\workspace\quant-frontend

# 构建
npm run build

# 回到本地项目目录打包
tar -czf dist.tar.gz -C dist .

# 备份服务器旧目录
ssh -p <SSH_PORT> root@<APP_PUBLIC_IP> 'cp -a /var/www/quant-frontend /var/www/quant-frontend.bak.$(date +%Y%m%d%H%M%S)'

# 上传并覆盖
scp -P <SSH_PORT> D:\workspace\quant-frontend\dist.tar.gz root@<APP_PUBLIC_IP>:/tmp/dist.tar.gz
ssh -p <SSH_PORT> root@<APP_PUBLIC_IP> 'tar -xzf /tmp/dist.tar.gz -C /var/www/quant-frontend/'
```

> **不要直接执行 `rm -rf /var/www/quant-frontend/*` 后再解压。**
>
> 前端资源带 hash，`index.html` 可能被浏览器或 CDN 缓存。删除旧 assets 后，使用旧 `index.html` 的浏览器会请求不存在的 chunk，出现 404 和动态 import 失败。正确做法是先保留旧 assets，覆盖解压新包；必要时再清理长期不再使用的旧文件。

发布后浏览器建议强制刷新一次（Ctrl+F5 或清站点数据）。

### 9.3 systemd 配置

路径：`/etc/systemd/system/quant-backend.service`

```ini
[Unit]
Description=Quant Backend Spring Boot Service
After=network.target

[Service]
Type=simple
User=root
WorkingDirectory=/opt/quant-backend
EnvironmentFile=/opt/quant-backend/.env

ExecStart=/usr/bin/java -Xms512m -Xmx1g -jar /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar
ExecStop=/bin/kill -15 $MAINPID

Restart=on-failure
RestartSec=10

StandardOutput=append:/opt/quant-backend/logs/stdout.log
StandardError=append:/opt/quant-backend/logs/stderr.log

[Install]
WantedBy=multi-user.target
```

修改后：

```bash
systemctl daemon-reload
systemctl restart quant-backend
```

### 9.4 后端 `.env`

路径：`/opt/quant-backend/.env`，权限必须为 `600`。

```bash
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://<DB_PRIVATE_IP>:5432/stock_db
DB_USER=stock_user
DB_PASSWORD=<database-password>
JWT_SECRET=<at-least-32-characters>
REDIS_HOST=<REDIS_HOST>
REDIS_PORT=6379
REDIS_PASSWORD=<redis-password>
CORS_ORIGINS=https://zizhenghua.com,https://www.zizhenghua.com
TRUSTED_PROXIES=127.0.0.1
DINGTALK_WEBHOOK=<optional>
DEEPSEEK_API_KEY=<optional>
ALIYUN_SMS_ACCESS_KEY_ID=<optional>
ALIYUN_SMS_ACCESS_KEY_SECRET=<optional>
ALIYUN_SMS_SIGN_NAME=恒锐创岳
ALIYUN_SMS_TEMPLATE_CODE=100001
```

注意：

- 数据采集脚本使用另外的 `/root/AKShare/.env`（数据库服务器）和 `/var/www/AKShare/.env`（应用服务器），不要把采集 token 放进后端 `.env`。
- 不要把真实 `.env` 内容提交到 Git 或文档中。
- `application.properties` 中有开发默认值，生产必须通过 `.env` 覆盖。

### 9.5 Nginx 配置

路径：`/etc/nginx/sites-available/default`

关键点：

- 前端静态文件：`root /var/www/quant-frontend;`
- API 代理：`location /api/ → http://127.0.0.1:8080`
- Swagger：`location ^~ /swagger-ui/` 配置 IP 白名单
- Actuator：`location /actuator/health` 仅内网（当前后端未引入 actuator，接口不存在）
- 安全拦截：`.env`、`.git`、`.yml` 等返回 404

建议为前端缓存配置：

```nginx
location = /index.html {
    add_header Cache-Control "no-cache";
}

location /assets/ {
    expires 1y;
    add_header Cache-Control "public, immutable";
}
```

### 9.6 回滚方式

部署前会生成带时间戳的备份：

```bash
# 查看后端备份
ls -lt /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar.bak.*

# 查看前端备份
ls -dt /var/www/quant-frontend.bak.*
```

后端回滚：

```bash
latest=$(ls -t /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar.bak.* | head -n 1)
cp "$latest" /opt/quant-backend/quant-backend-0.0.1-SNAPSHOT.jar
systemctl restart quant-backend
```

前端回滚：

```bash
latest=$(ls -dt /var/www/quant-frontend.bak.* | head -n 1)
rm -rf /var/www/quant-frontend/*
cp -a "$latest"/. /var/www/quant-frontend/
```

---

## 10. 监控与运维

### 10.1 应用机检查

```bash
# 后端服务
systemctl status quant-backend.service --no-pager

# 后端日志
tail -50 /opt/quant-backend/logs/quant-backend.log

# 磁盘 / 内存
df -h
free -h

# 后端错误
grep "ERROR" /opt/quant-backend/logs/quant-backend.log | tail -5

# Nginx 5xx
grep " 5[0-9][0-9] " /var/log/nginx/access.log | tail -5

# 数据更新任务
tail -50 /var/log/history_update.log
```

### 10.2 缓存机检查

```bash
ssh root@<CACHE_PUBLIC_IP>

# Redis 服务
systemctl status redis-server --no-pager

# Redis 日志
tail -50 /var/log/redis/redis-server.log

# Redis 内存和客户端
redis-cli -a "$REDIS_PASSWORD" INFO memory
redis-cli -a "$REDIS_PASSWORD" INFO clients

# 内存和 swap
free -h
swapon --show

# 内存保护日志
tail -50 /var/log/quant/memory-guard.log

# Uptime Kuma
docker ps | grep -i uptime
```

### 10.3 数据库检查

```bash
# 连接数
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db \
  -c "SELECT count(*) FROM pg_stat_activity WHERE datname = 'stock_db';"

# 最新数据日期
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db -c "SELECT MAX(date) FROM history;"
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db -c "SELECT MAX(\"日期\") FROM daily_basic;"
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db -c "SELECT MAX(trade_date) FROM adj_factor;"
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db -c "SELECT MAX(trade_date) FROM stk_limit;"
```

### 10.4 关键指标

| 指标 | 命令 |
|---|---|
| 应用进程 | `ps -p $(pgrep -f quant-backend) -o pid,rss,vsz` |
| JVM 内存 | `jstat -gc $(pgrep -f quant-backend) 1000 5` |
| 数据库连接 | `SELECT count(*) FROM pg_stat_activity` |
| Redis 内存 | `redis-cli -a "$REDIS_PASSWORD" INFO memory`（缓存机） |
| Redis 客户端 | `redis-cli -a "$REDIS_PASSWORD" INFO clients`（缓存机） |
| 磁盘 | `df -h` |
| 内存 | `free -h` |
| Redis swap | `swapon --show`（缓存机） |

### 10.5 日志位置

| 日志 | 路径 |
|---|---|
| 应用日志 | `/opt/quant-backend/logs/quant-backend.log` |
| 错误日志 | `/opt/quant-backend/logs/quant-backend-error.log` |
| 标准输出 | `/opt/quant-backend/logs/stdout.log` |
| 标准错误 | `/opt/quant-backend/logs/stderr.log` |
| Nginx 访问 | `/var/log/nginx/access.log` |
| Nginx 错误 | `/var/log/nginx/error.log` |
| Redis | `/var/log/redis/redis-server.log`（缓存机） |
| 内存保护 | `/var/log/quant/memory-guard.log`（缓存机） |
| 历史行情采集 | `/var/log/history_update.log`（应用机） |
| 数据采集（数据库机） | `/root/AKShare/update.log`、`/var/log/adj_factor.log`、`/var/log/stk_limit.log` 等 |

### 10.6 安全与运维待办

- Redis 6379 建议只允许应用机内网访问，并保留 `requirepass` 和 `protected-mode yes`。
- 公开部署前检查安全组，只开放必要的 Web、SSH 端口；不要把调试端口暴露到公网。
- Uptime Kuma 与 Redis 同机，主机宕机时监控也会失联；建议后续增加外部监控或统一日志/告警。
- 后端 `AlertService` 已配置钉钉 Webhook 用于服务器告警；统一日志采集尚未实施。
- 缓存机内存较小，内存保护脚本只处理 VS Code Remote/Copilot，不会终止 Redis；上线新服务前先评估内存。
- `application.properties` 中存在开发默认配置，生产必须确认 `.env` 覆盖且不泄露真实密钥。

---

## 11. 常见问题

### Q1：后端启动报 Connection refused

原因：数据库连不上。

排查：

```powershell
# 本地隧道是否开启
Test-NetConnection -ComputerName localhost -Port 5432
```

```bash
# 服务器侧
ssh root@<DB_PUBLIC_IP>
systemctl status postgresql
```

### Q2：后端启动报 password authentication failed

原因：`.env` 中的数据库密码错误。

排查：

```bash
cat /opt/quant-backend/.env | grep DB_
```

### Q3：前端请求 401

原因：JWT 过期/无效，或 API Key 无效。

排查：

- 浏览器 localStorage 中的 `accessToken` 是否过期；
- API Key 是否正确放在 `X-API-Key`；
- 无效 JWT 不会被当作匿名请求，可能直接返回 401；
- 清除站点数据后重新登录。

### Q4：前端请求 429

原因：触发限流或配额。

排查：

- 看响应体 `message`；
- 匿名数据接口为 10 次/分钟；
- 登录/API Key 为 300 次/分钟；
- API Key 另有每日 1000、每月 10000 默认配额；
- 等待窗口刷新或更换有效 Key。

### Q5：数据没更新

原因：采集任务未运行或当天数据不完整。

排查：

```bash
psql -h <DB_PRIVATE_IP> -U stock_user -d stock_db -c "SELECT MAX(date) FROM history;"
```

如果是旧日期，检查数据库服务器 cron 和应用服务器 `update_history_pg.py`。

### Q6：history 表加主键报错

原因：存在重复数据。

排查：

```sql
SELECT "代码", date, COUNT(*)
FROM history
GROUP BY "代码", date
HAVING COUNT(*) > 1
LIMIT 10;
```

### Q7：Redis 连不上

原因：缓存机 Redis 服务或网络异常。

排查：

```bash
ssh root@<CACHE_PUBLIC_IP>
systemctl status redis-server
tail -100 /var/log/redis/redis-server.log
```

确认应用机到 `<REDIS_HOST>:6379` 的网络和安全组来源 `<APP_PRIVATE_IP>`。

### Q8：Nginx 502

原因：后端没有启动或端口不可达。

排查：

```bash
systemctl status quant-backend.service
tail -50 /opt/quant-backend/logs/quant-backend.log
curl -i http://127.0.0.1:8080/api/stock/ranking
```

### Q9：Swagger 打开 403

原因：当前 IP 不在 Nginx 白名单。

排查：

```bash
grep -A 5 "swagger-ui" /etc/nginx/sites-available/default
curl https://ipinfo.io/ip
```

### Q10：跨域报错

原因：`CORS_ORIGINS` 未包含访问来源。

排查：

```bash
cat /opt/quant-backend/.env | grep CORS
```

期望包含：

```text
CORS_ORIGINS=https://zizhenghua.com,https://www.zizhenghua.com
```

### Q11：前端更新后部分页面 404 / 动态模块加载失败

原因：浏览器仍使用旧 `index.html`，而服务器已经删除了旧 hash assets。

处理：

- 部署前端时不要先删除整个目录，直接解压覆盖并保留旧 assets；
- 仓库建议 Nginx 对 `index.html` 设置 `no-cache`；
- 已受影响的浏览器清除站点数据或强制刷新。

### Q12：`/actuator/health` 返回 404

原因：当前项目未引入 `spring-boot-starter-actuator`；`application-prod.yml` 中的 management 配置不会自动生成接口。

处理：需要时增加 actuator 依赖，并确认 Nginx 只允许内网访问。

---

## 12. 代码规范

### 后端

- Controller 只做参数校验和调用 Service，不写业务逻辑。
- Service 负责业务逻辑和事务。
- Repository 只负责数据访问。
- 对外 API 使用 DTO，不直接返回 JPA 实体。
- 业务错误使用 `IllegalArgumentException`，鉴权失败使用 `UnauthorizedException`。
- 日志使用 `log.info` / `log.warn` / `log.error`，不要用 `System.out.println` 或 `e.printStackTrace()`。

### 前端

- 使用 `<script setup>` 和 Composition API。
- API 调用统一走 `src/api/index.js`。
- 错误由 Axios 拦截器统一提示，组件只做必要的本地处理。
- 样式使用 `<style scoped>`，全局样式放在 `src/styles/`。
- 图表组件注意容器尺寸；ECharts 在 0 尺寸容器中不会正确显示。

### Git 提交规范

```text
feat: 新功能
fix: 修复 bug
docs: 文档
style: 格式
refactor: 重构
test: 测试
chore: 杂项
```

示例：

```text
feat: 增加 API Key 校验拦截器
fix: 修复 turnover 单位不一致
docs: 更新 API 文档
```

---

## 附录：环境变量清单

| 变量 | 说明 | 是否必填 |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | 激活的 profile，生产为 `prod` | 生产必填 |
| `DB_URL` | 数据库 URL | 必填 |
| `DB_USER` | 数据库用户 | 必填 |
| `DB_PASSWORD` | 数据库密码 | 必填 |
| `JWT_SECRET` | JWT 密钥，至少 32 字符 | 必填 |
| `REDIS_HOST` | Redis 主机 | 生产必填 |
| `REDIS_PORT` | Redis 端口 | 生产必填 |
| `REDIS_PASSWORD` | Redis 密码 | 当前 Redis 开启 requirepass，生产必填 |
| `CORS_ORIGINS` | 允许的前端来源，逗号分隔 | 必填 |
| `TRUSTED_PROXIES` | 可信代理 IP，逗号分隔 | 建议配置，当前为 `127.0.0.1` |
| `DINGTALK_WEBHOOK` | 钉钉告警 Webhook | 可选 |
| `DEEPSEEK_API_KEY` | DeepSeek AI 密钥 | 使用 AI 时必填 |
| `ALIYUN_SMS_ACCESS_KEY_ID` | 阿里云短信 AccessKey ID | 使用短信时必填 |
| `ALIYUN_SMS_ACCESS_KEY_SECRET` | 阿里云短信 AccessKey Secret | 使用短信时必填 |
| `ALIYUN_SMS_SIGN_NAME` | 短信签名，默认 `恒锐创岳` | 可选 |
| `ALIYUN_SMS_TEMPLATE_CODE` | 短信模板，默认 `100001` | 可选 |

---

文档结束。
