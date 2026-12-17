package org.example.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("量化复盘数据 API")
                        .version("v1")
                        .description("""
                                A 股行情、财务、行业、因子数据 API。

                                本文档说明认证、限流、工具链、接口数据来源以及后端处理方式。具体请求参数和响应字段以各接口页面为准。

                                ---

                                ## 🚀 快速开始

                                ### 1. 获取 API Key

                                1. 访问 https://zizhenghua.com 注册账号
                                2. 登录后进入「账号设置」→「API Key 管理」
                                3. 点击「+ 创建新 Key」，复制保存（只显示一次）

                                ### 2. 调用示例

                                **curl**

                                    curl -H "X-API-Key: your_api_key_here" "https://zizhenghua.com/api/stock/realtime/600519"

                                **Python**

                                    import requests

                                    API_KEY = "your_api_key_here"
                                    BASE_URL = "https://zizhenghua.com/api"

                                    headers = {"X-API-Key": API_KEY}
                                    resp = requests.get(f"{BASE_URL}/stock/realtime/600519", headers=headers)
                                    print(resp.json())

                                **JavaScript**

                                    const API_KEY = "your_api_key_here";
                                    const BASE_URL = "https://zizhenghua.com/api";

                                    fetch(`${BASE_URL}/stock/realtime/600519`, {
                                      headers: { "X-API-Key": API_KEY }
                                    })
                                      .then(r => r.json())
                                      .then(data => console.log(data));

                                ### 3. 认证方式

                                支持 3 种方式（任选其一）：

                                - Header（推荐）：X-API-Key: your_api_key_here
                                - Query：?apiKey=your_api_key_here
                                - Bearer：Authorization: Bearer your_api_key_here

                                说明：

                                - 未登录 → 匿名限流（10 次/分钟）
                                - 登录用户 → JWT 认证（300 次/分钟）
                                - API Key → Key 认证 + 配额（300 次/分钟，1000 次/天，10000 次/月）

                                ---

                                ## 📦 SDK

                                除了直接调 REST API，还可以用官方 SDK。

                                ### Python

                                    pip install "zizhenghua-quant[all]"

                                    from quant_data_sdk import QuantDataClient

                                    client = QuantDataClient()
                                    data = client.stock.get_realtime("600519")
                                    print(data)

                                ### JavaScript / TypeScript

                                    npm install zizhenghua-quant

                                    import { QuantDataClient } from 'zizhenghua-quant';

                                    const client = new QuantDataClient({ apiKey: 'your_key' });
                                    const data = await client.stock.getRealtime('600519');

                                ### 更多

                                - GitHub: https://github.com/Zizhenghua/quant-data-sdk
                                - PyPI: https://pypi.org/project/zizhenghua-quant/
                                - npm: https://www.npmjs.com/package/zizhenghua-quant

                                ---

                                ## 🧩 OpenClaw Skill

                                给 OpenClaw AI 用的 A 股量化数据 Skill。

                                安装 Skill 后，OpenClaw 可直接查询 A 股行情、财务、行业、因子数据，无需手写 API 调用代码。

                                ### 仓库

                                - GitHub: https://github.com/Zizhenghua/quant-skill

                                ### 用途

                                - 让 OpenClaw AI 自动调用量化数据接口
                                - 支持自然语言查询（如「茅台最近 3 个月走势」）
                                - 适合快速验证策略、查询市场状态

                                ---

                                ## 📊 速率限制

                                每个用户（按 IP 或 API Key）双维度限流。

                                ### 匿名（无 Key）

                                - 每分钟最多 10 次
                                - 每分钟最多 10,000 行
                                - 不限制每日总量

                                ### 登录用户（JWT）

                                - 每分钟最多 300 次
                                - 每分钟最多 600,000 行
                                - 不限制每日总量

                                ### API Key 用户

                                - 每分钟最多 300 次
                                - 每分钟最多 600,000 行
                                - 每日最多 1,000 次
                                - 每月最多 10,000 次

                                ### 免费 Skill 通道

                                请求头携带 `X-Free-Skill: true` 时使用独立通道：

                                - 每分钟最多 30 次
                                - 每分钟最多 20,000 行
                                - 不依赖 API Key

                                ### AI 每日次数

                                | 接口 | 匿名 | 注册 / 登录用户 |
                                |------|------|----------------|
                                | AI 代码生成 | 30 次/天 | 100 次/天 |

                                `GET /api/agent/tools` 只返回 Agent 工具定义，不执行具体查询；实际数据查询由 MCP Server 使用普通数据接口完成。

                                ### 单次返回上限

                                - 单次返回行数：6,000 行
                                - /stock/detail 日期范围：最多 10 年
                                - /backtest-history/list 分页：每页最多 100 条
                                - 参数寻优：最多 10,000 个参数组合，单组合超时 30 秒

                                ### 超限响应

                                HTTP 429 Too Many Requests

                                    {
                                      "success": false,
                                      "message": "请求过于频繁（11/10 次/分钟），请稍后再试",
                                      "data": null
                                    }

                                限流窗口：60 秒窗口；超限后等待窗口重置。

                                ---

                                ## 🧭 接口数据源与处理

                                后端不是把数据库原始行直接透传给调用方。数据采集、入库、清洗、单位转换、聚合、计算和回测都在服务端完成，接口只返回处理后的结果。

                                ### 数据管道

                                | 数据表 | 上游数据 | 写入 / 更新 | 主要用途 |
                                |--------|----------|-------------|----------|
                                | realtime | 腾讯实时行情 | `fetch_unified.py`，交易日盘中定时抓取 | 榜单、市场统计、选股、实时行情 |
                                | history | 腾讯历史日线 | `update_history_pg.py`，工作日 16:30 拉取；保存不复权原始价；2021 年前包含指数 | K 线、回测、导出 |
                                | daily_basic | Tushare daily_basic | `fetch_daily_basic.py`，工作日 19:30 | PE/PB/PS、市值 |
                                | adj_factor | Tushare adj_factor | `fetch_adj_factor.py`，工作日 09:45 | 回测前复权 |
                                | stk_limit | Tushare stk_limit | `fetch_stk_limit.py`，工作日 09:50 | 回测涨跌停判断 |
                                | fin_indicator | AKShare 财务数据 | `fetch_financial_akshare.py`，每月 1 日 02:00 | 财务、选股、因子 |
                                | sw_index_daily | Tushare 申万指数 | `fetch_unified.py`，交易日抓取；`rt_sw_k` 权限不足时数据可能不完整 | 行业指数 |
                                | stock_basic | 基础信息采集 | `setup_stocks.py`，每月 1 日 01:00 | 代码、名称、交易所、市场 |

                                数据日期以数据库实际最新日期为准，本文档不写死运行日期。

                                ### 接口分组与数据来源

                                | 接口组 | 数据源 | 后端处理 |
                                |--------|--------|----------|
                                | `GET /api/stock/ranking`、`/losers`、`/turnover-ranking` | `realtime` | 排除名称含“指数”的记录；按涨跌幅或换手率排序取前 20；缓存结果 |
                                | `POST /api/stock/filter` | `realtime` + `fin_indicator` | 按股票代码关联每只股票最新一期财务数据；支持换手率、量比、成交额、涨跌幅、振幅、市值、ROE、毛利率、负债率过滤；默认 100 条，最大 6000 条；不缓存 |
                                | `GET /api/stock/detail/{code}` | `history` | 日期校验；默认最近 3 年，最多 10 年；最多返回最近 6000 行；换手率由小数转换为百分数；K 线原始价不复权 |
                                | `GET /api/stock/realtime/{code}` | `realtime` | 按代码读取快照；名称含“指数”返回空对象；NaN 转为 null |
                                | `GET /api/stock/basic/{code}` | `daily_basic` | 取该股票最新一期估值；市值从万元转换为亿元；日期格式化为 YYYY-MM-DD |
                                | `GET /api/market/stats`、`/histogram`、`/concentration`、`/volume-spike`、`/amplitude-extreme`、`/freshness` | `realtime` | 统计涨跌家数和涨跌停家数；按 1% 区间聚合涨跌幅；计算前 10% 成交额占比；筛选量比 > 3 且涨幅 2%~8% 的股票；筛选振幅 > 8% 的股票；freshness 不缓存 |
                                | `GET /api/sector/performance`、`/amount-ranking`、`/freshness` | `sw_index_daily` | 取最新交易日，按涨跌幅或成交额排序；数据不完整时以已有最新日期为准 |
                                | `GET /api/fin/latest/{code}`、`/history/{code}`、`/top/roe` | `fin_indicator` + `stock_basic` | 取最新报告期或最近 N 期；ROE 排名只比较每只股票最新一期；名称从 `stock_basic` 补充；NaN 转 null |
                                | `GET /api/factor/ranking` | `realtime` + `fin_indicator` | 通过 SQL 关联每只股票最新一期财报；按量比 15%、换手率 15%、涨跌幅 10%、ROE 30%、净利率 20%、资产负债率 10% 加权打分，负债率取反向得分；结果按总分降序，topN 最大 500 |
                                | `GET /api/stock-basic/list`、`/search`、`/{code}` | `stock_basic` | 列表按代码排序；搜索支持关键字分页；按代码返回代码、名称、交易所、市场 |
                                | `POST /api/backtest/run` | `history` + `adj_factor` + `stk_limit` | 在回测区间内临时计算前复权价；以区间最后交易日为基准；涨跌停判断使用原始开盘价与涨跌停价；默认使用 VOLUME_BREAKOUT 策略；包含手续费、滑点、印花税、止盈止损和可选大盘过滤 |
                                | `POST /api/multi-backtest/run` | `history` + `adj_factor` + `stk_limit` + 指数数据 | 同一套回测引擎；支持多股票、多策略、AND/OR 组合；每只股票并行执行；指数不参与复权 |
                                | `POST /api/auto-tune/run` | `history` + `adj_factor` + `stk_limit` | 复用回测引擎做止损/止盈网格搜索；最多 10000 个组合；单组合超时 30 秒；结果按指定目标排序 |
                                | `GET/POST/DELETE /api/backtest-history/...` | `backtest_history` | 按用户保存回测参数和结果 JSON；列表分页；详情和删除都校验记录归属 |
                                | `GET /api/export/history/{code}`、`POST /api/export/stocks` | `history` + 请求体股票列表 | 输出 CSV 文件流；历史行情导出直接输出原始表字段，不做接口层单位转换，也不做前复权 |
                                | `/api/auth/register`、`/login`、`/refresh`、`/profile/me`、`/update-nickname`、`/update-password`、`/account` | `users` | 密码使用 BCrypt；登录失败计数达到阈值后锁定；签发 JWT access/refresh token；tokenVersion 用于使旧 token 失效；注册时生成默认 API Key；部分写接口在 Swagger 中隐藏 |
                                | `/api/auth/send-sms`、`/api/auth/reset-password` | `users` + 阿里云短信 + 内存验证码缓存 | 校验手机号和场景；验证码 5 分钟有效、最多尝试 5 次；重置密码后递增 tokenVersion；验证码缓存为单机内存实现 |
                                | `/api/api-keys/list`、`/{id}/usage`、`/create` | `api_keys` + Redis | 读取/创建 Key；列表对 Key 脱敏；用量从 Redis 日/月计数器读取；默认每日 1000、每月 10000；单个用户最多 5 个 Key；部分管理接口在 Swagger 中隐藏 |
                                | `/api/user-stocks/list`、`/check` | `user_stocks` | 按当前登录用户读取自选股或检查某只股票是否已加入；添加/删除接口在 Swagger 中隐藏 |
                                | `POST /api/ai/generate-code`、`GET /api/ai/health` | DeepSeek API + Redis 用量 | 校验 prompt 长度不超过 2000、language 为 python/java；按身份统计每日次数；返回 DeepSeek 原始 Markdown 代码；health 返回是否已配置 DeepSeek |
                                | `GET /api/agent/tools` | AgentToolRegistry | 返回 Agent 工具的 OpenAI Function Calling JSON Schema；供 MCP Server 启动时加载 |
                                | `/api/admin/*` | `users` + `api_keys` + Redis | 管理员接口，仅 ADMIN 可访问；在 Swagger 中隐藏 |
                                | `/api/payment/*` | 无 | 支付预留接口，目前未实现；在 Swagger 中隐藏，生产环境不注册 |

                                ### 服务端处理规则

                                - 缓存：多数只读接口使用 Spring Cache（本地 Caffeine 或生产 Redis），默认 TTL 60 秒；`refresh=true` 可跳过缓存。
                                - 清洗：实时行情和财务字段中的 NaN 转为 null；指数名称含“指数”时从榜单和选股中排除；空数据返回空数组或空对象。
                                - 单位：历史日线换手率由小数乘以 100；估值市值由万元转换为亿元；API 返回的价格、成交量为统一单位，具体见「单位约定」。
                                - 限制：单次返回最多 6000 行；K 线时间范围最多 10 年；因子 topN 上限 500；回测历史每页最多 100 条。
                                - 响应：多数接口返回 `{success, message, data}`；部分原有只读接口直接返回数组或对象，导出接口直接返回 CSV 文件流；以各接口声明的响应为准。
                                - 回测：`history` 本身保存不复权原始价，回测查询时结合 `adj_factor` 临时计算前复权价；`stk_limit` 用于涨跌停判断；缺少复权因子会报错，缺少涨跌停价时回退到旧估算；指数不参与复权。
                                - 数据完整性：行业指数当前受上游接口权限限制，可能只覆盖部分交易日；K 线、财务、估值和回测结果中的具体日期以数据库最新数据为准。

                                ---

                                ## 🤖 AI Agent

                                供 MCP Server 调用的工具定义接口。

                                ### 接口

                                    GET /api/agent/tools

                                ### 可用工具

                                当前提供 13 个工具：

                                | 工具 | 说明 |
                                |------|------|
                                | get_stock_realtime | 个股实时行情 |
                                | get_stock_kline | 个股 K 线 |
                                | get_market_stats | 市场统计 |
                                | get_sector_performance | 行业涨跌幅 |
                                | filter_stocks | 多条件选股 |
                                | get_fin_latest | 最新财务指标 |
                                | run_backtest | 单股回测 |
                                | run_multi_backtest | 多股回测 |
                                | auto_tune | 止损/止盈参数寻优 |
                                | get_factor_ranking | 多因子排名 |
                                | get_fin_history | 财务历史 |
                                | generate_strategy_code | AI 生成策略代码 |
                                | analyze_stock | 单股综合分析 |

                                ### 用途

                                - MCP Server 启动时调用，拿到工具列表
                                - 注册到 Claude Desktop / Cursor 等 MCP 客户端
                                - 让 AI 自动调用数据接口

                                ---

                                ## 🤖 MCP Server

                                MCP Server 让 Claude Desktop / Cursor 等 AI 工具能直接调你的数据。

                                ### 安装

                                    pip install zizhenghua-mcp

                                ### 配置

                                    {
                                      "mcpServers": {
                                        "quant-data": {
                                          "command": "python",
                                          "args": ["-m", "quant_data_mcp.server"],
                                          "env": {
                                            "QUANT_API_KEY": ""
                                          }
                                        }
                                      }
                                    }

                                ### 更多

                                - GitHub: https://github.com/Zizhenghua/quant-data-mcp
                                - PyPI: https://pypi.org/project/zizhenghua-mcp/

                                ---

                                ## ❌ 错误码

                                - 200 成功：{"success": true, "message": "ok", "data": ...}
                                - 400 参数错误 / 业务规则不满足：{"success": false, "message": "参数错误", "data": null}
                                - 401 未登录 / API Key 无效 / 已禁用 / 已过期：{"success": false, "message": "请先登录", "data": null}
                                - 429 限流（次数或行数超限）：{"success": false, "message": "请求过于频繁，请稍后再试", "data": null}
                                - 500 服务器内部错误：{"success": false, "message": "服务器内部错误", "data": null}

                                说明：

                                - 所有错误响应都是统一的 {success, message, data} 格式
                                - data 字段在错误时为 null
                                - 不要根据 message 文案判断错误类型，请根据 HTTP 状态码

                                ---

                                ## 单位约定（对外 API 统一口径）

                                ### 价格 / 数量

                                - 价格（open / close / high / low / latestPrice）：元
                                - 成交量（volume）：股
                                - 成交额（amount）：元
                                - 市值（totalMv / circMv / marketCap）：亿元

                                ### 比率 / 百分比

                                - 换手率（turnover）：百分数（0.61 = 0.61%）
                                - 涨跌幅（changePercent）：百分数（5.2 = 5.2%）
                                - 振幅（amplitude）：百分数（8.5 = 8.5%）
                                - 量比（volumeRatio）：倍数（3.2）
                                - 财务比率（roe / netProfitMargin / debtToAssets / grossProfitMargin）：百分数

                                ### 财务金额

                                - 营业收入 / 净利润（revenue / netProfit）：万元
                                - 每股指标（eps / bps / operatingCashPerShare）：元

                                ### 估值

                                - pe / peTtm / pb / ps：倍数

                                ## 单位转换说明

                                后端在 API 层做了统一转换，数据库原始单位和 API 返回单位可能不同：

                                - turnover（history）：数据库是小数（0.0061），API 返回百分数（0.61），× 100
                                - turnover（realtime）：数据库是百分数（0.61），API 返回百分数（0.61），不变
                                - totalMv / circMv（daily_basic）：数据库是万元，API 返回亿元，÷ 10000
                                - marketCap（realtime）：数据库是亿元，API 返回亿元，不变
                                - date（daily_basic）：数据库是 YYYYMMDD，API 返回 YYYY-MM-DD，格式化

                                所以调用方看到的所有字段，都是「API 返回单位」这一列。

                                ## 日期格式

                                - history.date：YYYY-MM-DD
                                - daily_basic.date：YYYY-MM-DD（API 已格式化）
                                - fin_indicator.endDate：YYYY-MM-DD
                                - API 返回统一为 YYYY-MM-DD

                                ## 免责声明

                                数据仅供量化学习与策略回测研究之用，不构成任何投资建议。

                                AI 生成的代码不保证正确性，请自行检查后再使用。
                                """)
                        .contact(new Contact()
                                .name("訾**")
                                .url("https://zizhenghua.com"))
                        .license(new License()
                                .name("仅供学习研究")));
    }
}
