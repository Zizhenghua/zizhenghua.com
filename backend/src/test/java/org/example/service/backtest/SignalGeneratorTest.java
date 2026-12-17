package org.example.service.backtest;

import org.example.enums.StrategyType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 信号生成器单元测试
 * 覆盖：6 种策略单测 + AND/OR 组合
 */
class SignalGeneratorTest {

    /**
     * 构造测试用 Bar 数组
     */
    private Bar[] makeBars(double[] closes) {
        Bar[] bars = new Bar[closes.length];
        for (int i = 0; i < closes.length; i++) {
            Bar b = new Bar();
            b.date = String.format("2026-01-%02d", (i % 28) + 1);
            b.open = closes[i];
            b.close = closes[i];
            b.high = closes[i] + 1;
            b.low = closes[i] - 1;
            b.volume = 1000000;
            bars[i] = b;
        }
        return bars;
    }

    // ============ MA_CROSS ============
    @Test
    void testMAGoldenCross() {
        // 先跌后涨，制造金叉
        double[] closes = new double[40];
        for (int i = 0; i < 20; i++) closes[i] = 100 - i;
        for (int i = 20; i < 40; i++) closes[i] = 80 + (i - 20) * 2;

        Bar[] bars = makeBars(closes);
        SignalGenerator.SignalResult result = SignalGenerator.generate(StrategyType.MA_CROSS, bars);

        // 上涨段应该至少有一个买入信号
        boolean hasBuy = false;
        for (int i = 20; i < 40; i++) {
            if (result.buy[i]) { hasBuy = true; break; }
        }
        assertTrue(hasBuy, "上涨段应出现均线金叉买入信号");
    }

    // ============ 所有策略都返回同样长度的数组 ============
    @Test
    void testAllStrategiesReturnSameLength() {
        double[] closes = new double[50];
        for (int i = 0; i < 50; i++) closes[i] = 100 + Math.sin(i / 5.0) * 10;

        Bar[] bars = makeBars(closes);

        for (StrategyType type : StrategyType.values()) {
            SignalGenerator.SignalResult result = SignalGenerator.generate(type, bars);
            assertEquals(50, result.buy.length, "策略 " + type + " buy 长度错误");
            assertEquals(50, result.sell.length, "策略 " + type + " sell 长度错误");
        }
    }

    // ============ 所有策略都不抛异常 ============
    @Test
    void testAllStrategiesNoException() {
        double[] closes = new double[100];
        for (int i = 0; i < 100; i++) closes[i] = 100 + i * 0.5;

        Bar[] bars = makeBars(closes);

        for (StrategyType type : StrategyType.values()) {
            assertDoesNotThrow(() -> SignalGenerator.generate(type, bars),
                    "策略 " + type + " 抛出异常");
        }
    }

    // ============ 空数组不报错 ============
    @Test
    void testEmptyBars() {
        Bar[] emptyBars = new Bar[0];
        assertDoesNotThrow(() -> {
            for (StrategyType type : StrategyType.values()) {
                SignalGenerator.generate(type, emptyBars);
            }
        });
    }

    // ============ AND 模式 ============
    @Test
    void testCombinedAND() {
        double[] closes = new double[50];
        for (int i = 0; i < 50; i++) closes[i] = 100 + i;

        Bar[] bars = makeBars(closes);
        StrategyType[] strategies = {StrategyType.MA_CROSS, StrategyType.MACD};

        SignalGenerator.SignalResult result =
                SignalGenerator.generateCombined(strategies, "AND", bars);

        assertNotNull(result);
        assertEquals(50, result.buy.length);
        assertEquals(50, result.sell.length);
    }

    // ============ OR 模式 ============
    @Test
    void testCombinedOR() {
        double[] closes = new double[50];
        for (int i = 0; i < 50; i++) closes[i] = 100 + i;

        Bar[] bars = makeBars(closes);
        StrategyType[] strategies = {StrategyType.MA_CROSS, StrategyType.MACD};

        SignalGenerator.SignalResult result =
                SignalGenerator.generateCombined(strategies, "OR", bars);

        assertNotNull(result);
        assertEquals(50, result.buy.length);
    }

    // ============ OR 信号数 >= AND 信号数 ============
    @Test
    void testORMoreSignalsThanAND() {
        double[] closes = new double[100];
        for (int i = 0; i < 100; i++) closes[i] = 100 + Math.sin(i / 10.0) * 15;

        Bar[] bars = makeBars(closes);
        StrategyType[] strategies = {
                StrategyType.MA_CROSS,
                StrategyType.MACD,
                StrategyType.RSI
        };

        SignalGenerator.SignalResult resultAND =
                SignalGenerator.generateCombined(strategies, "AND", bars);
        SignalGenerator.SignalResult resultOR =
                SignalGenerator.generateCombined(strategies, "OR", bars);

        long buyCountAND = 0, buyCountOR = 0;
        for (int i = 0; i < 100; i++) {
            if (resultAND.buy[i]) buyCountAND++;
            if (resultOR.buy[i]) buyCountOR++;
        }

        assertTrue(buyCountOR >= buyCountAND,
                "OR 信号数 " + buyCountOR + " 应 >= AND 信号数 " + buyCountAND);
    }

    // ============ 空策略数组 ============
    @Test
    void testCombinedEmptyStrategies() {
        double[] closes = new double[50];
        for (int i = 0; i < 50; i++) closes[i] = 100 + i;

        Bar[] bars = makeBars(closes);
        StrategyType[] empty = {};

        // OR 模式下应为全 false
        SignalGenerator.SignalResult result =
                SignalGenerator.generateCombined(empty, "OR", bars);

        assertNotNull(result);
        for (int i = 0; i < 50; i++) {
            assertFalse(result.buy[i]);
        }
    }
}