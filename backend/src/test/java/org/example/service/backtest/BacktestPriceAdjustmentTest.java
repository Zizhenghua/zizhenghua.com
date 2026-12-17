package org.example.service.backtest;

import org.example.model.HistoryData;
import org.example.model.StkLimit;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BacktestPriceAdjustmentTest {

    @Test
    void adjustedPricesUseTheLastBarFactorAsBase() {
        HistoryData first = history("20240102", 100.0, 100.0, 105.0, 95.0, 1000.0);
        HistoryData second = history("20240103", 50.0, 50.0, 55.0, 45.0, 2000.0);

        Map<String, Double> factors = new HashMap<>();
        factors.put("2024-01-02", 1.0);
        factors.put("2024-01-03", 2.0);

        Bar[] bars = MultiBacktestEngine.buildAdjustedBars(
                List.of(first, second), factors, Map.of(), "600519");

        // 10 送 10 场景：原始价减半、因子翻倍，前复权后价格应连续
        assertEquals(50.0, bars[0].open, 1e-9);
        assertEquals(50.0, bars[0].close, 1e-9);
        assertEquals(52.5, bars[0].high, 1e-9);
        assertEquals(47.5, bars[0].low, 1e-9);
        assertEquals(50.0, bars[1].open, 1e-9);
        assertEquals(50.0, bars[1].close, 1e-9);
        assertEquals(1000.0, bars[0].volume, 1e-9);
    }

    @Test
    void limitFlagsUseRawOpenAndRealLimitPrices() {
        HistoryData first = history("20240104", 11.0, 10.5, 11.0, 10.4, 1000.0);
        HistoryData second = history("20240105", 9.0, 9.5, 9.6, 9.0, 1000.0);

        Map<String, Double> factors = new HashMap<>();
        factors.put("2024-01-04", 1.0);
        factors.put("2024-01-05", 1.0);

        Map<String, StkLimit> limits = new HashMap<>();
        limits.put("2024-01-04", limit("20240104", 10.0, 11.0, 9.0));
        limits.put("2024-01-05", limit("20240105", 10.0, 11.0, 9.0));

        Bar[] bars = MultiBacktestEngine.buildAdjustedBars(
                List.of(first, second), factors, limits, "600519");

        // 第一天原始开盘价等于涨停价，买不进
        assertTrue(bars[0].isLimitUp);
        assertFalse(bars[0].isLimitDown);

        // 第二天原始开盘价等于跌停价，卖不出
        assertFalse(bars[1].isLimitUp);
        assertTrue(bars[1].isLimitDown);
    }

    @Test
    void missingFactorForABarFailsInsteadOfSilentlyUsingRawPrice() {
        HistoryData first = history("20240102", 100.0, 100.0, 105.0, 95.0, 1000.0);
        HistoryData second = history("20240103", 50.0, 50.0, 55.0, 45.0, 2000.0);

        Map<String, Double> factors = new HashMap<>();
        factors.put("2024-01-02", 1.0);

        assertThrows(IllegalStateException.class, () ->
                MultiBacktestEngine.buildAdjustedBars(
                        List.of(first, second), factors, Map.of(), "600519"));
    }

    private HistoryData history(String date, double open, double close,
                                double high, double low, double volume) {
        HistoryData data = new HistoryData();
        data.setCode("600519");
        data.setDate(date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6));
        data.setOpen(open);
        data.setClose(close);
        data.setHigh(high);
        data.setLow(low);
        data.setVolume(volume);
        data.setAmount(volume * close);
        return data;
    }

    private StkLimit limit(String date, double preClose, double upLimit, double downLimit) {
        StkLimit limit = new StkLimit();
        limit.setCode("600519");
        limit.setTradeDate(date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6));
        limit.setPreClose(preClose);
        limit.setUpLimit(upLimit);
        limit.setDownLimit(downLimit);
        return limit;
    }
}
