package org.example.service.backtest;

import org.example.enums.StrategyType;

public class SignalGenerator {

    // ---------- 原有单策略生成（保留） ----------
    public static SignalResult generate(StrategyType strategy, Bar[] bars) {
        double[] closes = extractCloses(bars);
        double[] highs = extractHighs(bars);
        double[] lows = extractLows(bars);
        double[] volumes = extractVolumes(bars);
        int len = bars.length;

        boolean[] buy = new boolean[len];
        boolean[] sell = new boolean[len];

        switch (strategy) {
            case MA_CROSS -> generateMaCross(closes, buy, sell);
            case MACD -> generateMacd(closes, buy, sell);
            case RSI -> generateRsi(closes, buy, sell);
            case BOLLINGER -> generateBollinger(closes, buy, sell);
            case KDJ -> generateKdj(highs, lows, closes, buy, sell);
            case VOLUME_BREAKOUT -> generateVolumeBreakout(closes, volumes, buy, sell);
        }

        return new SignalResult(buy, sell);
    }

    // ---------- 新增：多因子组合 ----------
    public static SignalResult generateCombined(StrategyType[] strategies, String mode, Bar[] bars) {
        int len = bars.length;
        int[] buyVotes = new int[len];
        int[] sellVotes = new int[len];

        // 1. 对每个策略生成信号并统计票数
        for (StrategyType strategy : strategies) {
            SignalResult single = generate(strategy, bars);
            for (int i = 0; i < len; i++) {
                if (single.buy[i]) buyVotes[i]++;
                if (single.sell[i]) sellVotes[i]++;
            }
        }

        boolean[] finalBuy = new boolean[len];
        boolean[] finalSell = new boolean[len];
        int total = strategies.length;

        for (int i = 0; i < len; i++) {
            if ("AND".equalsIgnoreCase(mode)) {
                // 必须全部触发（适合过滤假信号）
                finalBuy[i] = buyVotes[i] == total;
                finalSell[i] = sellVotes[i] == total;
            } else {
                // OR（任一触发即可，适合捕捉早期机会）
                finalBuy[i] = buyVotes[i] > 0;
                finalSell[i] = sellVotes[i] > 0;
            }
        }
        return new SignalResult(finalBuy, finalSell);
    }

    // ---------- 以下各策略生成方法保持不变 ----------
    private static void generateMaCross(double[] closes, boolean[] buy, boolean[] sell) {
        double[] ma5 = TechnicalIndicators.ma(closes, 5);
        double[] ma20 = TechnicalIndicators.ma(closes, 20);
        for (int i = 1; i < closes.length; i++) {
            if (i < 20) continue;
            if (ma5[i - 1] <= ma20[i - 1] && ma5[i] > ma20[i]) buy[i] = true;
            if (ma5[i - 1] >= ma20[i - 1] && ma5[i] < ma20[i]) sell[i] = true;
        }
    }

    private static void generateMacd(double[] closes, boolean[] buy, boolean[] sell) {
        double[][] macd = TechnicalIndicators.macd(closes, 12, 26, 9);
        double[] diff = macd[0];
        double[] dea = macd[1];
        for (int i = 1; i < closes.length; i++) {
            if (i < 26) continue;
            if (diff[i - 1] <= dea[i - 1] && diff[i] > dea[i]) buy[i] = true;
            if (diff[i - 1] >= dea[i - 1] && diff[i] < dea[i]) sell[i] = true;
        }
    }

    private static void generateRsi(double[] closes, boolean[] buy, boolean[] sell) {
        double[] rsi = TechnicalIndicators.rsi(closes, 14);
        for (int i = 1; i < closes.length; i++) {
            if (i < 14) continue;
            if (rsi[i] < 30) buy[i] = true;
            if (rsi[i] > 70) sell[i] = true;
        }
    }

    private static void generateBollinger(double[] closes, boolean[] buy, boolean[] sell) {
        double[][] bb = TechnicalIndicators.bollinger(closes, 20, 2.0);
        double[] upper = bb[0];
        double[] lower = bb[2];
        for (int i = 1; i < closes.length; i++) {
            if (i < 20) continue;
            if (closes[i] <= lower[i]) buy[i] = true;
            if (closes[i] >= upper[i]) sell[i] = true;
        }
    }

    private static void generateKdj(double[] highs, double[] lows, double[] closes, boolean[] buy, boolean[] sell) {
        double[][] kdj = TechnicalIndicators.kdj(highs, lows, closes, 9);
        double[] k = kdj[0];
        double[] d = kdj[1];
        for (int i = 1; i < closes.length; i++) {
            if (i < 9) continue;
            if (k[i - 1] <= d[i - 1] && k[i] > d[i]) buy[i] = true;
            if (k[i - 1] >= d[i - 1] && k[i] < d[i]) sell[i] = true;
        }
    }

    private static void generateVolumeBreakout(double[] closes, double[] volumes, boolean[] buy, boolean[] sell) {
        double[] ma5Volume = TechnicalIndicators.ma(volumes, 5);
        for (int i = 1; i < closes.length; i++) {
            if (i < 5) continue;
            if (volumes[i] > ma5Volume[i] * 1.5 && (closes[i] - closes[i - 1]) / closes[i - 1] > 0.03) {
                buy[i] = true;
            }
            if ((closes[i] - closes[i - 1]) / closes[i - 1] < -0.05) sell[i] = true;
        }
    }

    // ---------- 辅助方法 ----------
    private static double[] extractCloses(Bar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].close;
        return arr;
    }

    private static double[] extractHighs(Bar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].high;
        return arr;
    }

    private static double[] extractLows(Bar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].low;
        return arr;
    }

    private static double[] extractVolumes(Bar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].volume;
        return arr;
    }

    // ---------- 内部类 ----------
    public static class SignalResult {
        public final boolean[] buy;
        public final boolean[] sell;
        public SignalResult(boolean[] buy, boolean[] sell) {
            this.buy = buy;
            this.sell = sell;
        }
    }
}