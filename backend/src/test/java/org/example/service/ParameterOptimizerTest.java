package org.example.service;

import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ParameterOptimizerTest {

    @Mock
    private MultiBacktestEngine engine;

    @InjectMocks
    private ParameterOptimizer optimizer;

    private MultiBacktestResult mockResult(double returnPct, double winRate, double maxDrawdown) {
        MultiBacktestResult.SingleBacktestResult single = new MultiBacktestResult.SingleBacktestResult();
        single.setCode("600519");
        single.setStrategyReturn(returnPct);
        single.setWinRate(winRate);
        single.setMaxDrawdown(maxDrawdown);
        single.setTradeCount(5);

        MultiBacktestResult result = new MultiBacktestResult();
        result.setResults(List.of(single));
        return result;
    }

    private MultiBacktestRequest baseRequest() {
        MultiBacktestRequest req = new MultiBacktestRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyTypes(Collections.singletonList("MA_CROSS"));
        req.setCombinationMode("AND");
        req.setPositionRatio(0.5);
        req.setStopLoss(-5);
        req.setTakeProfit(10);
        req.setInitialCapital(1000000);
        return req;
    }

    /**
     * 网格搜索 stopLoss：从 -10 到 0，步长 2 → 6 个值
     */
    @Test
    void testGridSearchStopLoss() {
        when(engine.run(any())).thenReturn(mockResult(10, 60, 5));

        ParameterOptimizer.OptimizationResult result = optimizer.gridSearch(
                baseRequest(), "stopLoss", -10, 0, 2
        );

        assertNotNull(result);
        assertEquals(6, result.getAllResults().size());
        assertNotNull(result.getBestResult());
    }

    /**
     * 最佳参数：评分最高的被选中
     * 评分公式：strategyReturn + winRate * 2 - maxDrawdown
     */
    @Test
    void testBestParamSelected() {
        when(engine.run(any()))
                .thenReturn(mockResult(50, 80, 5))    // 高
                .thenReturn(mockResult(10, 50, 20))   // 低
                .thenReturn(mockResult(10, 50, 20))
                .thenReturn(mockResult(10, 50, 20));

        ParameterOptimizer.OptimizationResult result = optimizer.gridSearch(
                baseRequest(), "stopLoss", -6, 0, 2
        );

        // 最佳值应该是 -6（第一次调用的参数）
        assertEquals(-6, result.getBestParamValue(), 0.01);
    }

    /**
     * 克隆请求：不修改原请求
     */
    @Test
    void testCloneRequestDoesNotMutateOriginal() {
        when(engine.run(any())).thenReturn(mockResult(10, 50, 5));

        MultiBacktestRequest original = baseRequest();
        double originalStopLoss = original.getStopLoss();

        optimizer.gridSearch(original, "stopLoss", -10, 0, 2);

        // 原请求的 stopLoss 不应被修改
        assertEquals(originalStopLoss, original.getStopLoss(), 0.01);
    }

    /**
     * 空结果：不应崩溃
     */
    @Test
    void testEmptyResult() {
        when(engine.run(any())).thenReturn(new MultiBacktestResult());

        ParameterOptimizer.OptimizationResult result = optimizer.gridSearch(
                baseRequest(), "stopLoss", -10, 0, 2
        );

        assertNotNull(result);
        assertEquals(6, result.getAllResults().size());
    }

    /**
     * 🆕 不支持的参数名：应该抛 IllegalArgumentException
     */
    @Test
    void testUnknownParam() {
        // 不支持的参数名应该抛 IllegalArgumentException，而不是静默返回
        assertThrows(IllegalArgumentException.class,
                () -> optimizer.gridSearch(baseRequest(), "unknownParam", 0, 10, 2));
    }
}