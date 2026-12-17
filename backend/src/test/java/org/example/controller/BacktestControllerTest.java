package org.example.controller;

import org.example.dto.BacktestRequest;
import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BacktestControllerTest {

    @Mock private MultiBacktestEngine engine;

    @InjectMocks private BacktestController controller;

    private BacktestRequest buildRequest(String code) {
        BacktestRequest req = new BacktestRequest();
        req.setCode(code);
        req.setStartDate("2024-01-01");
        req.setEndDate("2024-12-31");
        req.setStopLoss(-5);
        req.setTakeProfit(10);
        return req;
    }

    private MultiBacktestResult mockResult(String code) {
        MultiBacktestResult.SingleBacktestResult single = new MultiBacktestResult.SingleBacktestResult();
        single.setCode(code);
        single.setName("测试");
        single.setStrategyReturn(15.5);
        single.setWinRate(60);
        single.setTradeCount(5);

        MultiBacktestResult result = new MultiBacktestResult();
        result.setResults(List.of(single));
        return result;
    }

    // ============================================================
    // 正常回测
    // ============================================================

    @Test
    @DisplayName("正常回测：返回单股结果")
    @SuppressWarnings("unchecked")
    void testRunBacktestSuccess() {
        when(engine.run(any(MultiBacktestRequest.class)))
                .thenReturn(mockResult("600519"));

        Map<String, Object> result = controller.runBacktest(buildRequest("600519"));

        assertTrue((Boolean) result.get("success"));
        assertEquals("回测完成", result.get("message"));

        MultiBacktestResult.SingleBacktestResult data =
                (MultiBacktestResult.SingleBacktestResult) result.get("data");
        assertEquals("600519", data.getCode());
        assertEquals(15.5, data.getStrategyReturn(), 0.01);
    }

    @Test
    @DisplayName("正常回测：正确构造 MultiBacktestRequest")
    void testRunBacktestBuildsRequest() {
        when(engine.run(any())).thenReturn(mockResult("600519"));

        controller.runBacktest(buildRequest("600519"));

        ArgumentCaptor<MultiBacktestRequest> captor =
                ArgumentCaptor.forClass(MultiBacktestRequest.class);
        verify(engine).run(captor.capture());

        MultiBacktestRequest captured = captor.getValue();
        assertEquals(Collections.singletonList("600519"), captured.getCodes());
        assertEquals("2024-01-01", captured.getStartDate());
        assertEquals("2024-12-31", captured.getEndDate());
        assertEquals(-5, captured.getStopLoss(), 0.01);
        assertEquals(10, captured.getTakeProfit(), 0.01);
        assertEquals(1000000, captured.getInitialCapital(), 0.01);
        assertEquals(1.0, captured.getPositionRatio(), 0.01);
        assertFalse(captured.isEnableMarketFilter());
    }

    // ============================================================
    // 参数校验
    // ============================================================

    @Test
    @DisplayName("失败：股票代码为空")
    void testRunBacktestMissingCode() {
        BacktestRequest req = new BacktestRequest();
        req.setCode("");
        req.setStartDate("2024-01-01");
        req.setEndDate("2024-12-31");

        Map<String, Object> result = controller.runBacktest(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("股票代码不能为空", result.get("message"));
        verify(engine, never()).run(any());
    }

    @Test
    @DisplayName("失败：股票代码为 null")
    void testRunBacktestNullCode() {
        BacktestRequest req = new BacktestRequest();
        req.setStartDate("2024-01-01");
        req.setEndDate("2024-12-31");

        Map<String, Object> result = controller.runBacktest(req);

        assertFalse((Boolean) result.get("success"));
        verify(engine, never()).run(any());
    }

    // ============================================================
    // 数据不足
    // ============================================================

    @Test
    @DisplayName("数据不足：engine 返回 null")
    void testRunBacktestEngineReturnsNull() {
        when(engine.run(any())).thenReturn(null);

        Map<String, Object> result = controller.runBacktest(buildRequest("600519"));

        assertFalse((Boolean) result.get("success"));
        assertEquals("数据不足，无法回测", result.get("message"));
    }

    @Test
    @DisplayName("数据不足：results 为空")
    void testRunBacktestEmptyResults() {
        MultiBacktestResult empty = new MultiBacktestResult();
        empty.setResults(Collections.emptyList());
        when(engine.run(any())).thenReturn(empty);

        Map<String, Object> result = controller.runBacktest(buildRequest("600519"));

        assertFalse((Boolean) result.get("success"));
        assertEquals("数据不足，无法回测", result.get("message"));
    }
}