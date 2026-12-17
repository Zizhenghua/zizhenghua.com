package org.example.service.backtest;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TechnicalIndicatorsTest {

    @Test
    void testMA_SimpleCase() {
        double[] prices = {1, 2, 3, 4, 5};
        double[] ma = TechnicalIndicators.ma(prices, 3);
        assertEquals(0, ma[0]);
        assertEquals(0, ma[1]);
        assertEquals(2.0, ma[2], 1e-6);
        assertEquals(3.0, ma[3], 1e-6);
        assertEquals(4.0, ma[4], 1e-6);
    }

    @Test
    void testMA_Window1EqualsOriginal() {
        double[] prices = {10, 20, 30};
        double[] ma = TechnicalIndicators.ma(prices, 1);
        assertArrayEquals(prices, ma, 1e-6);
    }

    @Test
    void testMA_EmptyArray() {
        double[] ma = TechnicalIndicators.ma(new double[]{}, 3);
        assertEquals(0, ma.length);
    }

    @Test
    void testEMA_FirstValueEqualsPrice() {
        double[] prices = {10, 20, 30};
        double[] ema = TechnicalIndicators.ema(prices, 3);
        assertEquals(10.0, ema[0], 1e-6);
    }

    @Test
    void testEMA_LengthMatches() {
        double[] prices = new double[100];
        for (int i = 0; i < 100; i++) prices[i] = 100 + i;
        double[] ema = TechnicalIndicators.ema(prices, 12);
        assertEquals(100, ema.length);
    }

    @Test
    void testMACD_LengthMatches() {
        double[] prices = new double[100];
        for (int i = 0; i < 100; i++) prices[i] = 100 + i;
        double[][] macd = TechnicalIndicators.macd(prices, 12, 26, 9);
        assertEquals(3, macd.length);
        assertEquals(100, macd[0].length);
        assertEquals(100, macd[1].length);
        assertEquals(100, macd[2].length);
    }

    @Test
    void testMACD_UptrendDiffPositive() {
        double[] prices = new double[50];
        for (int i = 0; i < 50; i++) prices[i] = 100 + i;
        double[][] macd = TechnicalIndicators.macd(prices, 12, 26, 9);
        double[] diff = macd[0];
        assertTrue(diff[49] > 0);
    }

    // ============================================================
    // RSI
    // ============================================================

    @Test
    void testRSI_AllUp_ShouldBeNear100() {
        double[] prices = new double[30];
        for (int i = 0; i < 30; i++) prices[i] = 100 + i;
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        assertTrue(rsi[29] > 90, "全涨时 RSI 应 > 90，实际: " + rsi[29]);
    }

    @Test
    void testRSI_AllDown_ShouldBeNear0() {
        double[] prices = new double[30];
        for (int i = 0; i < 30; i++) prices[i] = 100 - i;
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        assertTrue(rsi[29] < 10, "全跌时 RSI 应 < 10，实际: " + rsi[29]);
    }

    @Test
    void testRSI_FirstPeriodPointsAre50() {
        double[] prices = new double[30];
        for (int i = 0; i < 30; i++) prices[i] = 100 + i;
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        for (int i = 0; i < 14; i++) {
            assertEquals(50.0, rsi[i], 1e-6, "前 14 个点应为 50，索引 " + i);
        }
    }

    @Test
    void testRSI_FlatPrices_ShouldBe50() {
        double[] prices = new double[30];
        for (int i = 0; i < 30; i++) prices[i] = 100;
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        // 价格无变化，avgGain = avgLoss = 0 → 50
        assertEquals(50.0, rsi[29], 1e-6, "价格不变时 RSI 应为 50");
    }

    @Test
    void testRSI_ValueInRange() {
        double[] prices = new double[50];
        for (int i = 0; i < 50; i++) prices[i] = 100 + Math.sin(i / 5.0) * 20;
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        for (int i = 14; i < 50; i++) {
            assertTrue(rsi[i] >= 0 && rsi[i] <= 100,
                    "RSI 应在 0~100 之间，索引 " + i + " 值 " + rsi[i]);
        }
    }

    @Test
    void testRSI_DataShorterThanPeriod() {
        double[] prices = {100, 101, 102};
        double[] rsi = TechnicalIndicators.rsi(prices, 14);
        // 数据不足时全部填 50
        for (double v : rsi) {
            assertEquals(50.0, v, 1e-6);
        }
    }

    @Test
    void testRSI_EmptyArray() {
        double[] rsi = TechnicalIndicators.rsi(new double[]{}, 14);
        assertEquals(0, rsi.length);
    }

    /**
     * 🆕 验证索引不错位：
     * 构造一段"先涨后跌"的数据，最后一天是下跌。
     * 修复前的实现会用 prices[i+1] 更新，导致最后一天的值实际反映了"未来"。
     * 修复后，最后一天的 RSI 应该反映最后一天的下跌。
     */
    @Test
    void testRSI_NoIndexShift() {
        // 前 20 天涨，后 10 天跌
        double[] prices = new double[30];
        for (int i = 0; i < 20; i++) prices[i] = 100 + i;
        for (int i = 20; i < 30; i++) prices[i] = 120 - (i - 20) * 2;

        double[] rsi = TechnicalIndicators.rsi(prices, 14);

        // 最后一天继续下跌，RSI 应该比第 19 天（上涨末期）低
        assertTrue(rsi[29] < rsi[19],
                "下跌后 RSI 应低于上涨末期，实际 rsi[19]=" + rsi[19] + ", rsi[29]=" + rsi[29]);
    }

    // ============================================================
    // Bollinger
    // ============================================================

    @Test
    void testBollinger_LengthMatches() {
        double[] prices = new double[50];
        for (int i = 0; i < 50; i++) prices[i] = 100 + Math.sin(i / 5.0) * 5;
        double[][] bb = TechnicalIndicators.bollinger(prices, 20, 2.0);
        assertEquals(3, bb.length);
        assertEquals(50, bb[0].length);
        assertEquals(50, bb[1].length);
        assertEquals(50, bb[2].length);
    }

    @Test
    void testBollinger_UpperGreaterThanLower() {
        double[] prices = new double[50];
        for (int i = 0; i < 50; i++) prices[i] = 100 + Math.sin(i / 5.0) * 5;
        double[][] bb = TechnicalIndicators.bollinger(prices, 20, 2.0);
        for (int i = 19; i < 50; i++) {
            assertTrue(bb[0][i] > bb[1][i]);
            assertTrue(bb[1][i] > bb[2][i]);
        }
    }

    // ============================================================
    // KDJ
    // ============================================================

    @Test
    void testKDJ_LengthMatches() {
        int len = 50;
        double[] highs = new double[len];
        double[] lows = new double[len];
        double[] closes = new double[len];
        for (int i = 0; i < len; i++) {
            closes[i] = 100 + Math.sin(i / 5.0) * 10;
            highs[i] = closes[i] + 2;
            lows[i] = closes[i] - 2;
        }
        double[][] kdj = TechnicalIndicators.kdj(highs, lows, closes, 9);
        assertEquals(3, kdj.length);
        assertEquals(len, kdj[0].length);
        assertEquals(len, kdj[1].length);
        assertEquals(len, kdj[2].length);
    }

    @Test
    void testKDJ_KandDInRange() {
        int len = 50;
        double[] highs = new double[len];
        double[] lows = new double[len];
        double[] closes = new double[len];
        for (int i = 0; i < len; i++) {
            closes[i] = 100 + Math.sin(i / 5.0) * 10;
            highs[i] = closes[i] + 2;
            lows[i] = closes[i] - 2;
        }
        double[][] kdj = TechnicalIndicators.kdj(highs, lows, closes, 9);
        for (int i = 9; i < len; i++) {
            assertTrue(kdj[0][i] >= 0 && kdj[0][i] <= 100);
            assertTrue(kdj[1][i] >= 0 && kdj[1][i] <= 100);
        }
    }

    /**
     * 🆕 一字板：high == low，rsv 取 50，不应抛异常、不应产生 NaN
     */
    @Test
    void testKDJ_LimitUpWithNoRange() {
        int len = 30;
        double[] highs = new double[len];
        double[] lows = new double[len];
        double[] closes = new double[len];
        // 模拟一字板：high == low == close
        for (int i = 0; i < len; i++) {
            closes[i] = 100;
            highs[i] = 100;
            lows[i] = 100;
        }

        double[][] kdj = assertDoesNotThrow(
                () -> TechnicalIndicators.kdj(highs, lows, closes, 9),
                "一字板不应抛异常"
        );

        // K/D 应为有限值，且不产生 NaN
        for (int i = 0; i < len; i++) {
            assertFalse(Double.isNaN(kdj[0][i]), "K 不应为 NaN，索引 " + i);
            assertFalse(Double.isNaN(kdj[1][i]), "D 不应为 NaN，索引 " + i);
            assertFalse(Double.isNaN(kdj[2][i]), "J 不应为 NaN，索引 " + i);
        }

        // K/D 应保持在 0~100 之间
        for (int i = 9; i < len; i++) {
            assertTrue(kdj[0][i] >= 0 && kdj[0][i] <= 100);
            assertTrue(kdj[1][i] >= 0 && kdj[1][i] <= 100);
        }
    }

    /**
     * 🆕 混合场景：部分一字板 + 部分正常波动
     */
    @Test
    void testKDJ_MixedLimitAndNormal() {
        int len = 30;
        double[] highs = new double[len];
        double[] lows = new double[len];
        double[] closes = new double[len];
        for (int i = 0; i < len; i++) {
            if (i % 5 == 0) {
                // 一字板
                closes[i] = 100;
                highs[i] = 100;
                lows[i] = 100;
            } else {
                closes[i] = 100 + Math.sin(i / 3.0) * 5;
                highs[i] = closes[i] + 2;
                lows[i] = closes[i] - 2;
            }
        }

        double[][] kdj = assertDoesNotThrow(
                () -> TechnicalIndicators.kdj(highs, lows, closes, 9)
        );

        for (int i = 0; i < len; i++) {
            assertFalse(Double.isNaN(kdj[0][i]));
            assertFalse(Double.isNaN(kdj[1][i]));
            assertFalse(Double.isNaN(kdj[2][i]));
        }
    }
}