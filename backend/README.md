# quant-backend

![Backend Tests](https://github.com/Zizhenghua/zizhenghua.com/actions/workflows/test.yml/badge.svg)

A股量化分析与回测平台（后端）

## 技术栈

- **Spring Boot** 3.3.4
- **Java** 17
- **PostgreSQL** 16
- **JWT** 双 Token 认证（Access + Refresh）
- **Maven** 3.9.16
- **JUnit 5** + Mockito

## 功能模块

| 模块 | 说明 |
|---|---|
| 认证 | 手机号注册/登录、JWT、短信验证码找回密码 |
| 市场 | 涨跌统计、涨跌幅分布、量比异动、振幅极端 |
| 行业 | 申万一级行业涨跌幅、成交额排行 |
| 个股 | 涨幅榜、换手率榜、多条件选股（技术+财务） |
| 财务 | 最新指标、历史趋势、ROE 排名 |
| 多因子 | 6 因子加权打分（量比/换手/涨幅/ROE/毛利率/负债率） |
| **回测引擎** | 6 种策略（MA/MACD/RSI/BOLL/KDJ/放量）、AND/OR 组合、大盘择时、交易成本、止盈止损 |
| 参数优化 | 止损/止盈网格搜索 |
| 自选股 | 增删查 |
| 定时任务 | 每日市场/自选股钉钉推送 |

## 测试

```bash
mvn test
