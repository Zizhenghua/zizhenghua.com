package org.example.service.backtest;

import lombok.extern.slf4j.Slf4j;
import org.example.dto.TradeRecord;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Slf4j
public class TradeSimulator {

    private static final double DEFAULT_COMMISSION_RATE = 0.0003;
    private static final double DEFAULT_SLIPPAGE = 0.001;
    private static final double DEFAULT_STAMP_TAX = 0.001;

    public static SimulationResult simulate(Bar[] bars, boolean[] buy, boolean[] sell,
                                            double stopLoss, double takeProfit,
                                            double initialCapital,
                                            double positionRatio,
                                            String startDate, String endDate) {
        return simulate(bars, buy, sell, stopLoss, takeProfit,
                initialCapital, positionRatio,
                DEFAULT_COMMISSION_RATE, DEFAULT_SLIPPAGE, DEFAULT_STAMP_TAX,
                startDate, endDate);
    }

    public static SimulationResult simulate(Bar[] bars, boolean[] buy, boolean[] sell,
                                            double stopLoss, double takeProfit,
                                            double initialCapital,
                                            double positionRatio,
                                            double commissionRate,
                                            double slippage,
                                            double stampTax,
                                            String startDate, String endDate) {

        // ============================================================
        // 🆕 单位保护：约定 stopLoss <= 0（负数止损），takeProfit >= 0（正数止盈）
        // 即使调用方绕过 DTO 校验传了正数止损，也自动纠正，避免"一开仓就止损"
        // ============================================================
        if (stopLoss > 0) {
            log.warn("stopLoss 传入了正数 {}，已自动纠正为 -{}（约定：止损为负数）", stopLoss, stopLoss);
            stopLoss = -stopLoss;
        }
        if (takeProfit < 0) {
            log.warn("takeProfit 传入了负数 {}，已自动纠正为 {}（约定：止盈为正数）", takeProfit, -takeProfit);
            takeProfit = -takeProfit;
        }

        List<TradeRecord> trades = new ArrayList<>();
        List<SignalPoint> signals = new ArrayList<>();
        double[] strategyNav = new double[bars.length];
        double[] holdNav = new double[bars.length];
        double cash = initialCapital;
        double position = 0;
        double buyPrice = 0;
        String buyDate = "";
        boolean hasPosition = false;
        double holdValue = 1.0;

        if (positionRatio <= 0 || positionRatio > 1) positionRatio = 1.0;

        int skippedBuyLimitUp = 0;
        int skippedSellLimitDown = 0;
        int skippedSuspended = 0;

        log.info("========== 回测开始 ==========");
        log.info("初始资金: {}, 仓位比例: {}, 手续费率: {}, 滑点: {}, 印花税: {}",
                initialCapital, positionRatio, commissionRate, slippage, stampTax);
        // 🆕 打印最终生效的止损止盈（纠正后）
        log.info("止损: {}%, 止盈: {}%", stopLoss, takeProfit);

        for (int i = 0; i < bars.length; i++) {
            double close = bars[i].close;
            double open = bars[i].open;
            double high = bars[i].high;
            double low = bars[i].low;

            // ===== 基准净值（买入持有）=====
            if (i == 0) holdValue = 1.0;
            else holdValue *= close / bars[i - 1].close;
            holdNav[i] = holdValue;

            // ===== 停牌处理 =====
            if (bars[i].isSuspended) {
                skippedSuspended++;
                double currentValue = hasPosition ? position * close + cash : cash;
                strategyNav[i] = currentValue / initialCapital;
                continue;
            }

            // ============================================================
            // 1. 买入：昨日信号 → 今日开盘价成交
            // ============================================================
            if (i > 0 && buy[i - 1] && !hasPosition && cash > 0) {
                if (bars[i].isLimitUp) {
                    skippedBuyLimitUp++;
                    log.debug("【跳过买入】涨停无法买入 at {}", bars[i].date);
                    double currentValue = cash;
                    strategyNav[i] = currentValue / initialCapital;
                    continue;
                }

                double actualPrice = open * (1 + slippage);
                double investAmount = cash * positionRatio;
                double commission = investAmount * commissionRate;
                double effectiveInvest = investAmount - commission;
                if (effectiveInvest <= 0) {
                    log.warn("手续费过高，无法买入");
                    continue;
                }
                position = effectiveInvest / actualPrice;
                cash -= investAmount;
                buyPrice = actualPrice;
                buyDate = bars[i].date;
                hasPosition = true;

                signals.add(new SignalPoint(bars[i].date, "BUY", actualPrice, "SIGNAL"));

                log.debug("【买入】日期: {}, 价格(开盘+滑点): {}, 投入: {}, 持仓: {}, 剩余现金: {}",
                        buyDate, String.format("%.2f", actualPrice), effectiveInvest, position, cash);
            }

            // ============================================================
            // 2. 卖出信号：昨日信号 → 今日开盘价成交
            // ============================================================
            if (i > 0 && sell[i - 1] && hasPosition) {
                if (bars[i].isLimitDown) {
                    skippedSellLimitDown++;
                    log.debug("【跳过卖出】跌停无法卖出 at {}", bars[i].date);
                    double currentValue = position * close + cash;
                    strategyNav[i] = currentValue / initialCapital;
                    continue;
                }

                double actualPrice = open * (1 - slippage);
                double grossValue = position * actualPrice;
                double commission = grossValue * commissionRate;
                double tax = grossValue * stampTax;
                double netValue = grossValue - commission - tax;
                double profit = (actualPrice - buyPrice) / buyPrice * 100;
                trades.add(createTrade(buyDate, bars[i].date, buyPrice, actualPrice, profit));
                cash += netValue;
                position = 0;
                hasPosition = false;

                signals.add(new SignalPoint(bars[i].date, "SELL", actualPrice, "SIGNAL"));

                log.debug("【卖出】日期: {}, 价格(开盘-滑点): {}, 盈亏: {}%, 现金: {}",
                        bars[i].date, String.format("%.2f", actualPrice), String.format("%.2f", profit), cash);
            }

            // ============================================================
            // 3. 止损止盈：盘中触及触发价 → 按触发价成交
            // ============================================================
            if (hasPosition) {
                double stopLossPrice = buyPrice * (1 + stopLoss / 100.0);
                double takeProfitPrice = buyPrice * (1 + takeProfit / 100.0);

                boolean hitStopLoss = low <= stopLossPrice;
                boolean hitTakeProfit = high >= takeProfitPrice;

                if (hitStopLoss || hitTakeProfit) {
                    if (bars[i].isLimitDown) {
                        skippedSellLimitDown++;
                        log.debug("【跳过止损止盈】跌停无法卖出 at {}", bars[i].date);
                        double currentValue = position * close + cash;
                        strategyNav[i] = currentValue / initialCapital;
                        continue;
                    }

                    double triggerPrice = hitStopLoss ? stopLossPrice : takeProfitPrice;
                    double actualPrice = triggerPrice * (1 - slippage);

                    double grossValue = position * actualPrice;
                    double commission = grossValue * commissionRate;
                    double tax = grossValue * stampTax;
                    double netValue = grossValue - commission - tax;
                    double profitPct = (actualPrice - buyPrice) / buyPrice * 100;

                    trades.add(createTrade(buyDate, bars[i].date, buyPrice, actualPrice, profitPct));
                    cash += netValue;
                    position = 0;
                    hasPosition = false;

                    String reason = hitStopLoss ? "STOP_LOSS" : "TAKE_PROFIT";
                    signals.add(new SignalPoint(bars[i].date, "SELL", actualPrice, reason));

                    log.debug("【{}】日期: {}, 触发价: {}, 成交价: {}, 盈亏: {}%, 现金: {}",
                            hitStopLoss ? "止损" : "止盈",
                            bars[i].date,
                            String.format("%.2f", triggerPrice),
                            String.format("%.2f", actualPrice),
                            String.format("%.2f", profitPct),
                            cash);
                }
            }

            double currentValue = hasPosition ? position * close + cash : cash;
            strategyNav[i] = currentValue / initialCapital;
        }

        // ============================================================
        // 最后一天：强制平仓
        // ============================================================
        if (hasPosition) {
            Bar last = bars[bars.length - 1];
            if (last.isLimitDown) {
                log.debug("【跳过强制平仓】最后一天跌停 at {}", last.date);
                strategyNav[bars.length - 1] = (position * last.close + cash) / initialCapital;
            } else {
                double actualPrice = last.close * (1 - slippage);
                double grossValue = position * actualPrice;
                double commission = grossValue * commissionRate;
                double tax = grossValue * stampTax;
                double netValue = grossValue - commission - tax;
                double profitPct = (actualPrice - buyPrice) / buyPrice * 100;
                trades.add(createTrade(buyDate, last.date, buyPrice, actualPrice, profitPct));
                cash += netValue;
                position = 0;
                hasPosition = false;

                signals.add(new SignalPoint(last.date, "SELL", actualPrice, "FORCE_CLOSE"));

                log.debug("【强制平仓】日期: {}, 价格: {}, 盈亏: {}%, 现金: {}",
                        last.date, String.format("%.2f", actualPrice), String.format("%.2f", profitPct), cash);
            }
        }

        double finalNav = strategyNav[bars.length - 1];
        double finalHoldNav = holdNav[bars.length - 1];
        double strategyReturn = (finalNav - 1) * 100;
        double holdReturn = (finalHoldNav - 1) * 100;

        long days = ChronoUnit.DAYS.between(
                LocalDate.parse(startDate, DateTimeFormatter.ISO_LOCAL_DATE),
                LocalDate.parse(endDate, DateTimeFormatter.ISO_LOCAL_DATE)
        );
        double years = days / 365.25;

        double cagr;
        if (years < 0.082) {
            cagr = 0;
        } else {
            cagr = (Math.pow(finalNav, 1.0 / years) - 1) * 100;
            if (cagr > 1000) cagr = 1000;
            if (cagr < -100) cagr = -100;
        }

        double maxDrawdown = 0;
        double peak = strategyNav[0];
        for (double val : strategyNav) {
            if (val > peak) peak = val;
            double dd = (peak - val) / peak * 100;
            if (dd > maxDrawdown) maxDrawdown = dd;
        }

        long winTrades = trades.stream().filter(t -> t.getProfitPercent() > 0).count();
        double winRate = trades.isEmpty() ? 0 : (double) winTrades / trades.size() * 100;

        // ============================================================
        // 风险调整指标
        // ============================================================
        double riskFreeRate = 2.0;

        // 年化波动率
        double[] dailyReturns = new double[strategyNav.length];
        for (int i = 1; i < strategyNav.length; i++) {
            dailyReturns[i] = strategyNav[i] / strategyNav[i - 1] - 1;
        }
        double meanReturn = 0;
        for (int i = 1; i < dailyReturns.length; i++) meanReturn += dailyReturns[i];
        meanReturn /= Math.max(dailyReturns.length - 1, 1);
        double variance = 0;
        for (int i = 1; i < dailyReturns.length; i++) {
            variance += Math.pow(dailyReturns[i] - meanReturn, 2);
        }
        variance /= Math.max(dailyReturns.length - 1, 1);
        double dailyVolatility = Math.sqrt(variance);
        double annualVolatility = dailyVolatility * Math.sqrt(252) * 100;

        // 下行波动率
        double downsideVariance = 0;
        int downsideCount = 0;
        for (int i = 1; i < dailyReturns.length; i++) {
            if (dailyReturns[i] < 0) {
                downsideVariance += dailyReturns[i] * dailyReturns[i];
                downsideCount++;
            }
        }
        double downsideVolatility = downsideCount > 0
                ? Math.sqrt(downsideVariance / downsideCount) * Math.sqrt(252) * 100
                : 0;

        // 夏普、索提诺、卡玛：加最小阈值，避免除极小值
        double sharpe = (annualVolatility > 0.01)
                ? (cagr - riskFreeRate) / annualVolatility
                : 0;
        double sortino = (downsideVolatility > 0.01)
                ? (cagr - riskFreeRate) / downsideVolatility
                : 0;
        double calmar = (maxDrawdown > 0.01)
                ? cagr / maxDrawdown
                : 0;

        // 盈亏比
        double avgProfit = trades.stream()
                .filter(t -> t.getProfitPercent() > 0)
                .mapToDouble(t -> t.getProfitPercent())
                .average().orElse(0);
        double avgLoss = Math.abs(trades.stream()
                .filter(t -> t.getProfitPercent() < 0)
                .mapToDouble(t -> t.getProfitPercent())
                .average().orElse(0));
        double profitLossRatio = avgLoss > 0.01 ? avgProfit / avgLoss : 0;

        log.info("========== 回测结果 ==========");
        log.info("策略收益: {}%, 持有收益: {}%, 年化: {}%",
                String.format("%.2f", strategyReturn),
                String.format("%.2f", holdReturn),
                String.format("%.2f", cagr));
        log.info("交易次数: {}, 胜率: {}%, 最大回撤: {}%",
                trades.size(),
                String.format("%.2f", winRate),
                String.format("%.2f", maxDrawdown));
        log.info("夏普: {}, 索提诺: {}, 卡玛: {}, 盈亏比: {}",
                String.format("%.2f", sharpe),
                String.format("%.2f", sortino),
                String.format("%.2f", calmar),
                String.format("%.2f", profitLossRatio));
        log.info("年化波动率: {}%, 下行波动率: {}%",
                String.format("%.2f", annualVolatility),
                String.format("%.2f", downsideVolatility));
        log.info("跳过交易: 涨停买入 {} 次, 跌停卖出 {} 次, 停牌 {} 天",
                skippedBuyLimitUp, skippedSellLimitDown, skippedSuspended);
        log.info("========== 回测结束 ==========");

        return new SimulationResult(strategyReturn, holdReturn, cagr, maxDrawdown,
                trades.size(), winRate, trades, strategyNav, holdNav, signals,
                sharpe, sortino, calmar, profitLossRatio,
                annualVolatility, downsideVolatility);
    }

    private static TradeRecord createTrade(String buyDate, String sellDate,
                                           double buyPrice, double sellPrice, double profit) {
        TradeRecord t = new TradeRecord();
        t.setBuyDate(buyDate);
        t.setSellDate(sellDate);
        t.setBuyPrice(buyPrice);
        t.setSellPrice(sellPrice);
        t.setProfitPercent(profit);

        try {
            long days = ChronoUnit.DAYS.between(
                    LocalDate.parse(buyDate, DateTimeFormatter.ISO_LOCAL_DATE),
                    LocalDate.parse(sellDate, DateTimeFormatter.ISO_LOCAL_DATE)
            );
            t.setHoldingDays((int) days);
        } catch (Exception e) {
            t.setHoldingDays(0);
        }
        return t;
    }

    public static class SignalPoint {
        public final String date;
        public final String type;
        public final double price;
        public final String reason;

        public SignalPoint(String date, String type, double price, String reason) {
            this.date = date;
            this.type = type;
            this.price = price;
            this.reason = reason;
        }
    }

    public static class SimulationResult {
        public final double strategyReturn;
        public final double holdReturn;
        public final double cagr;
        public final double maxDrawdown;
        public final int tradeCount;
        public final double winRate;
        public final List<TradeRecord> trades;
        public final double[] strategyNav;
        public final double[] holdNav;
        public final List<SignalPoint> signals;

        public final double sharpe;
        public final double sortino;
        public final double calmar;
        public final double profitLossRatio;
        public final double annualVolatility;
        public final double downsideVolatility;

        public SimulationResult(double sr, double hr, double cagr, double md,
                                int tc, double wr, List<TradeRecord> trades,
                                double[] strategyNav, double[] holdNav,
                                List<SignalPoint> signals,
                                double sharpe, double sortino, double calmar,
                                double profitLossRatio,
                                double annualVolatility, double downsideVolatility) {
            this.strategyReturn = sr;
            this.holdReturn = hr;
            this.cagr = cagr;
            this.maxDrawdown = md;
            this.tradeCount = tc;
            this.winRate = wr;
            this.trades = trades;
            this.strategyNav = strategyNav;
            this.holdNav = holdNav;
            this.signals = signals;
            this.sharpe = sharpe;
            this.sortino = sortino;
            this.calmar = calmar;
            this.profitLossRatio = profitLossRatio;
            this.annualVolatility = annualVolatility;
            this.downsideVolatility = downsideVolatility;
        }
    }
}