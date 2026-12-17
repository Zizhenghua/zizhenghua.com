package org.example.service.backtest;

import org.example.dto.TradeRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TradeSimulator 基础功能测试
 * 覆盖：买卖、止损止盈、手续费、胜率、强平、收益率、年化、信号次日成交
 */
class TradeSimulatorBasicTest {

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
    // 1. 基础买卖：信号次日开盘成交
    // ============================================================
    @Test
    void testSimpleBuySell() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(1, result.tradeCount);
        assertTrue(result.strategyReturn > 8 && result.strategyReturn < 10,
                "实际收益: " + result.strategyReturn);
        assertEquals(100.0, result.winRate, 0.1);

        TradeRecord t = result.trades.get(0);
        assertEquals("2026-01-02", t.getBuyDate());
        assertEquals("2026-01-03", t.getSellDate());
    }

    // ============================================================
    // 2. 止损：盘中 low 触及止损价
    // ============================================================
    @Test
    void testStopLossTriggered() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0, 9.4, 10.2, 9.3),
                makeBar("2026-01-03", 9.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -5, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(1, result.tradeCount);
        assertTrue(result.strategyReturn <= -4.0 && result.strategyReturn >= -6.0,
                "实际收益: " + result.strategyReturn);
    }

    // ============================================================
    // 3. 止盈：盘中 high 触及止盈价
    // ============================================================
    @Test
    void testTakeProfitTriggered() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0, 11.6, 11.8, 9.9),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -10, 15, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(1, result.tradeCount);
        assertTrue(result.strategyReturn >= 14.0,
                "实际收益: " + result.strategyReturn);
    }

    // ============================================================
    // 4. 手续费降低收益
    // ============================================================
    @Test
    void testCommissionReducesReturn() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult noCost = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );
        TradeSimulator.SimulationResult withCost = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0.0003, 0.001, 0.001,
                "2026-01-01", "2026-01-03"
        );

        assertTrue(withCost.strategyReturn < noCost.strategyReturn,
                "含成本收益 " + withCost.strategyReturn + " 应小于无成本 " + noCost.strategyReturn);
    }

    // ============================================================
    // 5. 胜率：2 笔交易，1 赚 1 亏
    // ============================================================
    @Test
    void testWinRate() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 10.0),
                makeBar("2026-01-03", 12.0),
                makeBar("2026-01-04", 13.0),
                makeBar("2026-01-05", 13.0),
                makeBar("2026-01-06", 11.0)
        };
        boolean[] buy = {true, false, true, false, false, false};
        boolean[] sell = {false, true, false, false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-06"
        );

        assertEquals(2, result.tradeCount);
        assertEquals(50.0, result.winRate, 0.1);
    }

    // ============================================================
    // 6. 最后一天强制平仓
    // ============================================================
    @Test
    void testForceCloseAtEnd() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 12.0),
                makeBar("2026-01-03", 14.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(1, result.tradeCount);
    }

    // ============================================================
    // 7. 交易记录含买卖日期和价格
    // ============================================================
    @Test
    void testTradesHaveBuySellDates() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        List<TradeRecord> trades = result.trades;
        assertEquals(1, trades.size());

        TradeRecord t = trades.get(0);
        assertEquals("2026-01-02", t.getBuyDate());
        assertEquals("2026-01-03", t.getSellDate());
        assertEquals(11.0, t.getBuyPrice(), 0.01);
        assertEquals(12.0, t.getSellPrice(), 0.01);
        assertTrue(t.getProfitPercent() > 0);
    }

    // ============================================================
    // 8. 最大回撤
    // ============================================================
    @Test
    void testMaxDrawdown() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0),
                makeBar("2026-01-04", 9.0),
                makeBar("2026-01-05", 8.0)
        };
        boolean[] buy = {true, false, false, false, false};
        boolean[] sell = {false, false, false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-05"
        );

        assertTrue(result.maxDrawdown > 15,
                "实际回撤: " + result.maxDrawdown);
    }

    // ============================================================
    // 9. 收益率计算
    // ============================================================
    @Test
    void testReturnCalculation() {
        Bar[] bars = {
                makeBar("2026-01-01", 100.0),
                makeBar("2026-01-02", 100.0),
                makeBar("2026-01-03", 110.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(10.0, result.strategyReturn, 0.5);
    }

    // ============================================================
    // 10. 年化：短周期返回 0
    // ============================================================
    @Test
    void testCagrShortPeriod() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0),
                makeBar("2026-01-02", 11.0),
                makeBar("2026-01-03", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        assertEquals(0.0, result.cagr, 0.01);
    }

    // ============================================================
    // 11. 年化：长周期（> 1 年）
    // ============================================================
    @Test
    void testCagrLongPeriod() {
        Bar[] bars = {
                makeBar("2024-01-01", 10.0),
                makeBar("2024-01-02", 10.0),
                makeBar("2026-01-01", 12.0)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2024-01-01", "2026-01-01"
        );

        assertTrue(result.cagr > 5 && result.cagr < 15,
                "2 年涨 20% 年化应约 9.5%，实际: " + result.cagr);
    }

    // ============================================================
    // 12. 信号次日开盘成交：买入价 = 次日开盘价
    // ============================================================
    @Test
    void testBuyAtNextOpen() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0, 10.0, 10.5, 9.5),
                makeBar("2026-01-02", 15.0, 16.0, 16.5, 14.5),
                makeBar("2026-01-03", 20.0, 20.0, 20.5, 19.5)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, true, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        TradeRecord t = result.trades.get(0);
        assertEquals(15.0, t.getBuyPrice(), 0.01);
        assertEquals(20.0, t.getSellPrice(), 0.01);
    }

    // ============================================================
    // 13. 止损用触发价成交，不是收盘价
    // ============================================================
    @Test
    void testStopLossUseTriggerPrice() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0, 10.0, 10.5, 9.5),
                makeBar("2026-01-02", 10.0, 9.0, 10.2, 8.0),
                makeBar("2026-01-03", 9.0, 9.0, 9.5, 8.5)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -5, 50, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        TradeRecord t = result.trades.get(0);
        assertEquals(9.5, t.getSellPrice(), 0.01);
        assertTrue(t.getProfitPercent() < 0 && t.getProfitPercent() > -6);
    }

    // ============================================================
    // 14. 止盈用触发价成交
    // ============================================================
    @Test
    void testTakeProfitUseTriggerPrice() {
        Bar[] bars = {
                makeBar("2026-01-01", 10.0, 10.0, 10.5, 9.5),
                makeBar("2026-01-02", 10.0, 12.0, 13.0, 9.9),
                makeBar("2026-01-03", 12.0, 12.0, 12.5, 11.5)
        };
        boolean[] buy = {true, false, false};
        boolean[] sell = {false, false, false};

        TradeSimulator.SimulationResult result = TradeSimulator.simulate(
                bars, buy, sell, -50, 15, 100000, 1.0, 0, 0, 0,
                "2026-01-01", "2026-01-03"
        );

        TradeRecord t = result.trades.get(0);
        assertEquals(11.5, t.getSellPrice(), 0.01);
        assertTrue(t.getProfitPercent() >= 14.0);
    }
}