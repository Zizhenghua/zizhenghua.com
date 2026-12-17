package org.example.service.backtest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TradeSimulator 边界场景测试
 * 覆盖：涨跌停、停牌、最后一天跌停、空信号
 */
class TradeSimulatorEdgeCaseTest {

    private Bar makeBar(String date, double price) {
        Bar b = new Bar();
        b.date = date;
        b.open = price;
        b.close = price;
        b.high = price + 0.5;
        b.low = price - 0.5;
        b.volume = 1000000;
        return b;
    }

    // 🆕 重载：指定 open/close/high/low
    private Bar makeBar(String date, double open, double close, double high, double low) {
        Bar b = new Bar();
        b.date = date;
        b.open = open;
        b.close = close;
        b.high = high;
        b.low = low;
        b.volume = 1000000;
        return b;
    }

    // ============================================================
    // 1. 涨停日不能买入
    // ============================================================
    @Test
    void testLimitUpCannotBuy() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        bars[1].prevClose = 10.0;
        bars[1].isLimitUp = true;
        bars[1].isLimitDown = false;
        bars[1].isSuspended = false;

        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(0, result.tradeCount);
    }

    // ============================================================
    // 2. 跌停日不能卖出
    // ============================================================
    @Test
    void testLimitDownCannotSell() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 9.0),
                makeBar("2026-01-04", 9.5)
        };
        bars[2].prevClose = 10.0;
        bars[2].isLimitUp = false;
        bars[2].isLimitDown = true;
        bars[2].isSuspended = false;

        boolean[] buy = {true, false, false, false};
        boolean[] sell = {false, true, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-04"
        );

        assertEquals(1, result.tradeCount);
        assertNotEquals("2026-01-03", result.trades.get(0).getSellDate());
        assertEquals("2026-01-04", result.trades.get(0).getSellDate());
    }

    // ============================================================
    // 3. 停牌日不能交易
    // ============================================================
    @Test
    void testSuspendedCannotTrade() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 11.0)
        };
        bars[1].volume = 0;
        bars[1].isSuspended = true;

        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(0, result.tradeCount);
    }

    // ============================================================
    // 4. 空信号：无交易
    // ============================================================
    @Test
    void testNoSignalNoTrade() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {false, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -10, 20, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(0, result.tradeCount);
        assertEquals(0.0, result.strategyReturn, 0.1);
        assertEquals(0.0, result.winRate, 0.1);
    }

    // ============================================================
    // 5. 最后一天跌停：不强平
    // ============================================================
    @Test
    void testLastDayLimitDownNoForceClose() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 9.9)
        };
        bars[2].prevClose = 11.0;
        bars[2].isLimitDown = true;

        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(0, result.tradeCount);
    }

    // ============================================================
    // 6. 涨停买入被跳过后，下一根 bar 仍可买入
    // ============================================================
    @Test
    void testBuyAfterLimitUpSkip() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0),
                makeBar("2026-01-04", 13.0)
        };
        bars[1].prevClose = 10.0;
        bars[1].isLimitUp = true;

        boolean[] buy = {true, true, false, false};
        boolean[] sell = {false, false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-04"
        );

        assertEquals(1, result.tradeCount);
        assertEquals("2026-01-03", result.trades.get(0).getBuyDate());
    }

    // ============================================================
    // 7. 持仓期间涨停：不影响持仓（不卖）
    // ============================================================
    @Test
    void testLimitUpDuringHolding() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 11.0),
                makeBar("2026-01-04", 12.0)
        };
        bars[2].prevClose = 10.0;
        bars[2].isLimitUp = true;

        boolean[] buy = {true, false, false, false};
        boolean[] sell = {false, false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-04"
        );

        assertEquals(1, result.tradeCount);
        assertTrue(result.trades.get(0).getProfitPercent() > 15);
    }

    // ============================================================
    // 8. 止损止盈同一天触发：按止损处理（保守）
    //    用 5 参数 makeBar
    // ============================================================
    @Test
    void testStopLossAndTakeProfitSameDay() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0, 10.0, 10.5, 9.5),
                makeBar("2026-01-02", 10.0, 9.0, 12.0, 8.0),
                makeBar("2026-01-03", 9.0, 9.0, 9.5, 8.5)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -5, 15, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(1, result.tradeCount);
        assertEquals(9.5, result.trades.get(0).getSellPrice(), 0.01);
        assertTrue(result.trades.get(0).getProfitPercent() < 0);
    }

    // ============================================================
    // 9. 仓位比例 50%：只用一半资金
    // ============================================================
    @Test
    void testPositionRatio() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult full = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );
        TradeSimulator.SimulationResult half = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 0.5, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(full.strategyReturn / 2, half.strategyReturn, 0.5);
    }

    // ============================================================
    // 10. 连续两次买卖
    // ============================================================
    @Test
    void testTwoRoundsTrading() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 12.0),
                makeBar("2026-01-04", 12.0),
                makeBar("2026-01-05", 14.0),
                makeBar("2026-01-06", 14.0)
        };
        boolean[] buy = {true, false, true, false, false, false};
        boolean[] sell = {false, true, false, true, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-06"
        );

        assertEquals(2, result.tradeCount);
        assertEquals(100.0, result.winRate, 0.1);
    }
}