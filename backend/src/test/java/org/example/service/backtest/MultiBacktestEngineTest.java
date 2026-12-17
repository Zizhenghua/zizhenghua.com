package org.example.service.backtest;

import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MultiBacktestEngine 集成测试
 *
 * ⚠️ 需要测试库 quant_test 有数据（history / stock_basic / realtime 等）
 *
 * 本地运行前：
 *   1. 开 SSH 隧道：ssh -L 5432:127.0.0.1:5432 root@47.98.222.84 -N
 *   2. 确认 application-test.yml 连的是 quant_test
 *   3. 确认测试库有 600519 / 000001 的历史数据（约 2763 条）
 *
 * 🆕 @Disabled 说明：
 *   - CI 环境没有 SSH 隧道 / 测试库，上下文加载会失败
 *   - 本地要跑这个测试，临时去掉 @Disabled 即可
 *   - 或者用 -Dintegration.test=true + @EnabledIfSystemProperty 控制
 */
@Disabled("需要真实数据库 + SSH 隧道，CI 环境跳过")
@SpringBootTest
@ActiveProfiles("test")
class MultiBacktestEngineTest {

    @Autowired
    private MultiBacktestEngine engine;

    /**
     * 单只股票回测（贵州茅台）
     */
    @Test
    void testRunSingleStock() {
        MultiBacktestRequest request = new MultiBacktestRequest();
        request.setCodes(Collections.singletonList("600519"));
        request.setStartDate("2024-01-01");
        request.setEndDate("2024-12-31");
        request.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        request.setCombinationMode("AND");
        request.setPositionRatio(1.0);
        request.setStopLoss(-10);
        request.setTakeProfit(20);
        request.setInitialCapital(1000000);
        request.setEnableMarketFilter(false);
        request.setCommissionRate(0.0003);
        request.setSlippage(0.001);
        request.setStampTax(0.001);

        MultiBacktestResult result = engine.run(request);

        assertNotNull(result);
        assertNotNull(result.getResults());
        assertEquals(1, result.getResults().size());
        assertEquals("600519", result.getResults().get(0).getCode());
    }

    /**
     * 多股票回测
     */
    @Test
    void testRunMultiStocks() {
        MultiBacktestRequest request = new MultiBacktestRequest();
        request.setCodes(Arrays.asList("600519", "000001"));
        request.setStartDate("2024-01-01");
        request.setEndDate("2024-12-31");
        request.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        request.setCombinationMode("AND");
        request.setPositionRatio(1.0);
        request.setStopLoss(-10);
        request.setTakeProfit(20);
        request.setInitialCapital(1000000);
        request.setEnableMarketFilter(false);
        request.setCommissionRate(0.0003);
        request.setSlippage(0.001);
        request.setStampTax(0.001);

        MultiBacktestResult result = engine.run(request);

        assertNotNull(result);
        assertNotNull(result.getResults());
        assertEquals(2, result.getResults().size());
    }

    /**
     * 基准净值应有 2 条（上证 + 中证 500）
     * ⚠️ 需要数据库里有 sh000001 和 sh000905 的历史数据
     */
    @Test
    void testBenchmarkValuesPresent() {
        MultiBacktestRequest request = new MultiBacktestRequest();
        request.setCodes(Collections.singletonList("600519"));
        request.setStartDate("2024-01-01");
        request.setEndDate("2024-12-31");
        request.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        request.setCombinationMode("AND");
        request.setPositionRatio(1.0);
        request.setStopLoss(-10);
        request.setTakeProfit(20);
        request.setInitialCapital(1000000);
        request.setEnableMarketFilter(false);

        MultiBacktestResult result = engine.run(request);

        assertNotNull(result.getDates());
        assertFalse(result.getDates().isEmpty());
        assertNotNull(result.getBenchmarkShValues());
        assertNotNull(result.getBenchmarkZz500Values());
    }

    /**
     * 🆕 启用大盘过滤：
     *   - 应该正常跑通
     *   - 交易次数应该 <= 未启用时的交易次数（过滤掉部分买入信号）
     *
     * ⚠️ 需要数据库里有 sh000300 的历史数据
     */
    @Test
    void testMarketFilterEnabled() {
        MultiBacktestRequest baselineReq = new MultiBacktestRequest();
        baselineReq.setCodes(Collections.singletonList("600519"));
        baselineReq.setStartDate("2024-01-01");
        baselineReq.setEndDate("2024-12-31");
        baselineReq.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        baselineReq.setCombinationMode("AND");
        baselineReq.setPositionRatio(1.0);
        baselineReq.setStopLoss(-10);
        baselineReq.setTakeProfit(20);
        baselineReq.setInitialCapital(1000000);
        baselineReq.setEnableMarketFilter(false);
        baselineReq.setCommissionRate(0.0003);
        baselineReq.setSlippage(0.001);
        baselineReq.setStampTax(0.001);

        MultiBacktestResult baseline = engine.run(baselineReq);
        assertNotNull(baseline);
        assertEquals(1, baseline.getResults().size());
        int baselineTrades = baseline.getResults().get(0).getTradeCount();

        MultiBacktestRequest filteredReq = new MultiBacktestRequest();
        filteredReq.setCodes(Collections.singletonList("600519"));
        filteredReq.setStartDate("2024-01-01");
        filteredReq.setEndDate("2024-12-31");
        filteredReq.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        filteredReq.setCombinationMode("AND");
        filteredReq.setPositionRatio(1.0);
        filteredReq.setStopLoss(-10);
        filteredReq.setTakeProfit(20);
        filteredReq.setInitialCapital(1000000);
        filteredReq.setEnableMarketFilter(true);
        filteredReq.setMarketIndexCode("sh000300");
        filteredReq.setCommissionRate(0.0003);
        filteredReq.setSlippage(0.001);
        filteredReq.setStampTax(0.001);

        MultiBacktestResult filtered = engine.run(filteredReq);
        assertNotNull(filtered);
        assertEquals(1, filtered.getResults().size());
        int filteredTrades = filtered.getResults().get(0).getTradeCount();

        assertTrue(filteredTrades <= baselineTrades,
                String.format("启用大盘过滤后交易次数(%d) 应 <= 未启用(%d)",
                        filteredTrades, baselineTrades));
    }
}