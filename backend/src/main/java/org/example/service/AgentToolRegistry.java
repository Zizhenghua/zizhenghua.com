package org.example.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 工具注册表
 *
 * 定义 MCP Server 可用的工具（JSON Schema 格式）
 */
@Service
public class AgentToolRegistry {

    /**
     * 返回所有工具定义（OpenAI Function Calling 格式）
     */
    public List<Map<String, Object>> getAllTools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        // ===== 原有 6 个 =====
        tools.add(getStockRealtime());
        tools.add(getStockKline());
        tools.add(getMarketStats());
        tools.add(getSectorPerformance());
        tools.add(filterStocks());
        tools.add(getFinLatest());
        // ===== 🆕 新增 7 个 =====
        tools.add(runBacktest());
        tools.add(runMultiBacktest());
        tools.add(autoTune());
        tools.add(getFactorRanking());
        tools.add(getFinHistory());
        tools.add(generateStrategyCode());
        tools.add(analyzeStock());
        return tools;
    }

    // ============================================================
    // 原有 6 个工具定义
    // ============================================================

    private Map<String, Object> getStockRealtime() {
        return tool(
                "get_stock_realtime",
                "获取个股实时行情（最新价、涨跌幅、换手率、量比、市值等）",
                Map.of(
                        "code", param("string", "股票代码，如 600519")
                ),
                List.of("code")
        );
    }

    private Map<String, Object> getStockKline() {
        return tool(
                "get_stock_kline",
                "获取个股 K 线数据（日线），最多 10 年，单次最多 6000 条",
                Map.of(
                        "code", param("string", "股票代码，如 600519"),
                        "startDate", param("string", "起始日期 YYYY-MM-DD"),
                        "endDate", param("string", "结束日期 YYYY-MM-DD")
                ),
                List.of("code")
        );
    }

    private Map<String, Object> getMarketStats() {
        return tool(
                "get_market_stats",
                "获取市场统计（涨跌家数、涨跌停家数）",
                Map.of(),
                List.of()
        );
    }

    private Map<String, Object> getSectorPerformance() {
        return tool(
                "get_sector_performance",
                "获取申万一级行业涨跌幅、成交额（按涨跌幅降序）",
                Map.of(),
                List.of()
        );
    }

    private Map<String, Object> filterStocks() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("minTurnover", param("number", "最小换手率（%）"));
        props.put("minVolumeRatio", param("number", "最小量比"));
        props.put("minAmount", param("number", "最小成交额（元）"));
        props.put("minChangePercent", param("number", "最小涨跌幅（%）"));
        props.put("minAmplitude", param("number", "最小振幅（%）"));
        props.put("minMarketCap", param("number", "最小总市值（万元）"));
        props.put("minRoe", param("number", "最小 ROE（%）"));
        props.put("minGrossMargin", param("number", "最小毛利率（%）"));
        props.put("maxDebtToAssets", param("number", "最大资产负债率（%）"));
        props.put("sortBy", param("string", "排序字段：volumeRatio / changePercent / turnover / amplitude"));
        props.put("sortOrder", param("string", "排序方向：asc / desc"));
        props.put("limit", param("number", "返回条数，默认 100，最大 6000"));

        return tool(
                "filter_stocks",
                "多条件选股（技术面 + 财务面）",
                props,
                List.of()
        );
    }

    private Map<String, Object> getFinLatest() {
        return tool(
                "get_fin_latest",
                "获取个股最新一期财务指标（ROE、净利率、负债率、EPS 等）",
                Map.of(
                        "code", param("string", "股票代码，如 600519")
                ),
                List.of("code")
        );
    }

    // ============================================================
    // 🆕 新增 7 个工具定义
    // ============================================================

    /**
     * 单股回测（实际走多股接口，传单只股票）
     */
    private Map<String, Object> runBacktest() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("code", param("string", "股票代码，如 600519"));
        props.put("startDate", param("string", "起始日期 YYYY-MM-DD"));
        props.put("endDate", param("string", "结束日期 YYYY-MM-DD"));
        props.put("strategyTypes", arrayParam(
                "策略列表：MA_CROSS / MACD / RSI / BOLLINGER / KDJ / VOLUME_BREAKOUT"));
        props.put("stopLoss", param("number", "止损（负数或 0），如 -5 表示跌 5% 止损"));
        props.put("takeProfit", param("number", "止盈（正数或 0），如 10 表示涨 10% 止盈"));
        props.put("enableMarketFilter", param("boolean", "是否启用大盘趋势过滤"));
        props.put("marketIndexCode", param("string", "大盘指数代码，默认 sh000300"));

        return tool(
                "run_backtest",
                "对单只股票运行策略回测。返回策略收益、最大回撤、夏普比率、胜率、交易记录。",
                props,
                List.of("code", "startDate", "endDate")
        );
    }

    /**
     * 多股回测
     */
    private Map<String, Object> runMultiBacktest() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("codes", arrayParam("股票代码列表，如 [\"600519\", \"000001\"]"));
        props.put("startDate", param("string", "起始日期 YYYY-MM-DD"));
        props.put("endDate", param("string", "结束日期 YYYY-MM-DD"));
        props.put("strategyTypes", arrayParam("策略列表：MA_CROSS / MACD / RSI / BOLLINGER / KDJ / VOLUME_BREAKOUT"));
        props.put("combinationMode", param("string", "组合模式：AND（全部满足）/ OR（任一满足）"));
        props.put("positionRatio", param("number", "仓位比例 0~1，默认 1.0"));
        props.put("stopLoss", param("number", "止损（负数或 0）"));
        props.put("takeProfit", param("number", "止盈（正数或 0）"));
        props.put("initialCapital", param("number", "初始资金，默认 1000000"));
        props.put("enableMarketFilter", param("boolean", "是否启用大盘趋势过滤"));
        props.put("marketIndexCode", param("string", "大盘指数代码，默认 sh000300"));

        return tool(
                "run_multi_backtest",
                "对多只股票批量运行策略回测，返回每只股票的结果和汇总统计。",
                props,
                List.of("codes", "startDate", "endDate")
        );
    }

    /**
     * 参数自动寻优
     */
    private Map<String, Object> autoTune() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("codes", arrayParam("股票代码列表"));
        props.put("startDate", param("string", "起始日期 YYYY-MM-DD"));
        props.put("endDate", param("string", "结束日期 YYYY-MM-DD"));
        props.put("strategyType", param("string", "单个策略类型：MA_CROSS / MACD / RSI / BOLLINGER / KDJ / VOLUME_BREAKOUT"));
        props.put("positionRatio", param("number", "仓位比例 0~1，默认 1.0"));
        props.put("minStopLoss", param("number", "止损下限（负数），如 -10"));
        props.put("maxStopLoss", param("number", "止损上限（负数或 0），如 0"));
        props.put("stepStopLoss", param("number", "止损步长（正数），如 2"));
        props.put("minTakeProfit", param("number", "止盈下限（正数或 0）"));
        props.put("maxTakeProfit", param("number", "止盈上限（正数），如 20"));
        props.put("stepTakeProfit", param("number", "止盈步长（正数），如 5"));
        props.put("optimizeTarget", param("string", "优化目标：RETURN（收益）/ SHARPE（夏普）"));

        return tool(
                "auto_tune",
                "网格搜索最佳止损/止盈参数。参数组合数上限 10000。",
                props,
                List.of("codes", "startDate", "endDate", "strategyType",
                        "minStopLoss", "maxStopLoss", "stepStopLoss",
                        "minTakeProfit", "maxTakeProfit", "stepTakeProfit")
        );
    }

    /**
     * 多因子综合排名
     */
    private Map<String, Object> getFactorRanking() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("topN", param("number", "返回条数，1-500，默认 20"));

        return tool(
                "get_factor_ranking",
                "多因子综合排名（量比 15% + 换手 15% + 涨跌幅 10% + ROE 30% + 净利率 20% + 负债率 10%）。",
                props,
                List.of()
        );
    }

    /**
     * 财务历史
     */
    private Map<String, Object> getFinHistory() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("code", param("string", "股票代码，如 600519"));
        props.put("n", param("number", "返回期数，默认 8，最大 6000"));

        return tool(
                "get_fin_history",
                "获取个股最近 N 期财务指标历史（ROE、净利率、EPS 等），按报告期降序。",
                props,
                List.of("code")
        );
    }

    /**
     * AI 生成策略代码
     */
    private Map<String, Object> generateStrategyCode() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("prompt", param("string",
                "自然语言描述，最长 2000 字符，如「茅台23年到25年的布林带回测」"));
        props.put("language", param("string", "python（默认）或 java"));

        return tool(
                "generate_strategy_code",
                "用自然语言描述回测需求，DeepSeek 生成对应的量化策略代码。返回 Markdown 代码块。",
                props,
                List.of("prompt")
        );
    }

    /**
     * 组合分析工具
     */
    private Map<String, Object> analyzeStock() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("code", param("string", "股票代码，如 600519"));

        return tool(
                "analyze_stock",
                "对单只股票做综合分析：一次调用返回实时行情 + 近1年K线 + 最新财务 + 多因子排名 + 技术信号。",
                props,
                List.of("code")
        );
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    private Map<String, Object> tool(String name, String description,
                                     Map<String, Object> properties,
                                     List<String> required) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        parameters.put("required", required);

        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", name);
        function.put("description", description);
        function.put("parameters", parameters);

        Map<String, Object> t = new LinkedHashMap<>();
        t.put("type", "function");
        t.put("function", function);
        return t;
    }

    private Map<String, Object> param(String type, String description) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", type);
        p.put("description", description);
        return p;
    }

    /**
     * 🆕 数组类型参数
     */
    private Map<String, Object> arrayParam(String description) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", "array");
        p.put("items", Map.of("type", "string"));
        p.put("description", description);
        return p;
    }
}