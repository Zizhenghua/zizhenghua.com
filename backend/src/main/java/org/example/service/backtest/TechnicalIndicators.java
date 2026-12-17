package org.example.service.backtest;

import java.util.Arrays;

public class TechnicalIndicators {

    /**
     * 简单移动平均线
     */
    public static double[] ma(double[] prices, int window) {
        double[] result = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            if (i < window - 1) {
                result[i] = 0;
                continue;
            }
            double sum = 0;
            for (int j = i - window + 1; j <= i; j++) {
                sum += prices[j];
            }
            result[i] = sum / window;
        }
        return result;
    }

    /**
     * 指数移动平均线
     */
    public static double[] ema(double[] prices, int period) {
        double[] result = new double[prices.length];
        double multiplier = 2.0 / (period + 1);
        for (int i = 0; i < prices.length; i++) {
            if (i == 0) {
                result[i] = prices[i];
            } else {
                result[i] = (prices[i] - result[i - 1]) * multiplier + result[i - 1];
            }
        }
        return result;
    }

    /**
     * MACD 指标
     * 返回 [DIFF, DEA, MACD]
     */
    public static double[][] macd(double[] prices, int fastPeriod, int slowPeriod, int signalPeriod) {
        double[] emaFast = ema(prices, fastPeriod);
        double[] emaSlow = ema(prices, slowPeriod);
        double[] diff = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            diff[i] = emaFast[i] - emaSlow[i];
        }
        double[] dea = ema(diff, signalPeriod);
        double[] macdLine = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            macdLine[i] = (diff[i] - dea[i]) * 2;
        }
        return new double[][]{diff, dea, macdLine};
    }

    /**
     * 相对强弱指标 RSI（标准 Wilder 平滑）
     *
     * 修复点：
     *   1. 前 period 个点固定为 50（预热期）
     *   2. 第 period 个点用前 period 天的平均涨跌幅计算
     *   3. 之后每个点用 Wilder 平滑：avg = (avg * (period - 1) + 当期值) / period
     *   4. 索引不再错位（原实现用 prices[i+1] 更新，导致第 i 个点的 RSI 实际用了未来数据）
     *
     * @param prices 收盘价序列
     * @param period 周期（通常 14）
     * @return 与 prices 等长的 RSI 数组，前 period 个点为 50
     */
    public static double[] rsi(double[] prices, int period) {
        double[] result = new double[prices.length];

        // 数据不足：全部填 50
        if (prices == null || prices.length < period + 1) {
            Arrays.fill(result, 50);
            return result;
        }

        // 1. 计算前 period 天的平均涨幅 / 平均跌幅
        double avgGain = 0;
        double avgLoss = 0;
        for (int i = 1; i <= period; i++) {
            double change = prices[i] - prices[i - 1];
            if (change > 0) avgGain += change;
            else avgLoss -= change;
        }
        avgGain /= period;
        avgLoss /= period;

        // 2. 第 period 个点的 RSI
        result[period] = calcRsiValue(avgGain, avgLoss);

        // 3. 从 period+1 开始，用 Wilder 平滑递推
        for (int i = period + 1; i < prices.length; i++) {
            double change = prices[i] - prices[i - 1];
            double gain = change > 0 ? change : 0;
            double loss = change < 0 ? -change : 0;

            avgGain = (avgGain * (period - 1) + gain) / period;
            avgLoss = (avgLoss * (period - 1) + loss) / period;

            result[i] = calcRsiValue(avgGain, avgLoss);
        }

        // 4. 前 period 个点填 50（预热期）
        for (int i = 0; i < period; i++) {
            result[i] = 50;
        }

        return result;
    }

    /**
     * 根据 avgGain / avgLoss 计算 RSI 值
     * 边界：
     *   - avgLoss == 0 且 avgGain == 0 → 50（价格无变化）
     *   - avgLoss == 0 且 avgGain > 0  → 100（全涨）
     */
    private static double calcRsiValue(double avgGain, double avgLoss) {
        if (avgLoss == 0) {
            return avgGain == 0 ? 50 : 100;
        }
        double rs = avgGain / avgLoss;
        return 100 - (100 / (1 + rs));
    }

    /**
     * 布林带
     * 返回 [上轨, 中轨, 下轨]
     */
    public static double[][] bollinger(double[] prices, int period, double stdDev) {
        double[] middle = ma(prices, period);
        double[] upper = new double[prices.length];
        double[] lower = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            if (i < period - 1) {
                upper[i] = 0;
                lower[i] = 0;
                continue;
            }
            double sum = 0;
            for (int j = i - period + 1; j <= i; j++) {
                sum += Math.pow(prices[j] - middle[i], 2);
            }
            double std = Math.sqrt(sum / period);
            upper[i] = middle[i] + stdDev * std;
            lower[i] = middle[i] - stdDev * std;
        }
        return new double[][]{upper, middle, lower};
    }

    /**
     * KDJ 指标
     * 返回 [K, D, J]
     *
     * 修复点：
     *   high - low == 0（一字板）时，rsv 取 50，避免除零
     */
    public static double[][] kdj(double[] highs, double[] lows, double[] closes, int n) {
        double[] k = new double[closes.length];
        double[] d = new double[closes.length];
        double[] j = new double[closes.length];
        double prevK = 50;
        double prevD = 50;
        for (int i = 0; i < closes.length; i++) {
            if (i < n - 1) {
                k[i] = 50;
                d[i] = 50;
                j[i] = 50;
                continue;
            }
            double high = highs[i];
            double low = lows[i];
            for (int t = i - n + 1; t <= i; t++) {
                if (highs[t] > high) high = highs[t];
                if (lows[t] < low) low = lows[t];
            }

            // 🆕 一字板保护：high == low 时 rsv 取 50
            double rsv;
            if (high - low == 0) {
                rsv = 50;
            } else {
                rsv = (closes[i] - low) / (high - low) * 100;
            }

            k[i] = (2.0 / 3) * prevK + (1.0 / 3) * rsv;
            d[i] = (2.0 / 3) * prevD + (1.0 / 3) * k[i];
            j[i] = 3 * k[i] - 2 * d[i];
            prevK = k[i];
            prevD = d[i];
        }
        return new double[][]{k, d, j};
    }
}