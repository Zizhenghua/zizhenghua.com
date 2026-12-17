package org.example.service.backtest;

import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.enums.StrategyType;
import org.example.model.AdjFactor;
import org.example.model.HistoryData;
import org.example.model.StkLimit;
import org.example.model.StockBasic;
import org.example.repository.AdjFactorRepository;
import org.example.repository.HistoryDataRepository;
import org.example.repository.StkLimitRepository;
import org.example.repository.StockBasicRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;

@Service
public class MultiBacktestEngine {

    private static final Logger log = LoggerFactory.getLogger(MultiBacktestEngine.class);

    @Autowired
    private HistoryDataRepository historyDataRepository;

    @Autowired
    private StockBasicRepository stockBasicRepository;

    @Autowired
    private AdjFactorRepository adjFactorRepository;

    @Autowired
    private StkLimitRepository stkLimitRepository;

    /**
     * 共享线程池（见 AsyncConfig）
     *
     * 为什么不再用 Executors.newFixedThreadPool：
     *   1. 每次 run 都 new，异常时可能不 shutdown，线程池泄漏
     *   2. 和 AutoTuneService 的线程池嵌套，DB 连接耗尽
     *   3. 改成共享 Bean 后，线程数可控，Spring 统一管理
     */
    @Autowired
    @Qualifier("backtestExecutor")
    private ThreadPoolTaskExecutor executor;

    /** 单只股票的最大等待时间（秒） */
    private static final long PER_STOCK_TIMEOUT_SECONDS = 30;

    /** 大盘过滤用的均线周期 */
    private static final int MARKET_MA_PERIOD = 20;

    public MultiBacktestResult run(MultiBacktestRequest request) {
        List<MultiBacktestResult.SingleBacktestResult> results = new ArrayList<>();
        List<SingleRunOutput> outputs = new ArrayList<>();

        List<Future<SingleRunOutput>> futures = new ArrayList<>();

        for (String code : request.getCodes()) {
            futures.add(executor.submit(() -> runSingle(code, request)));
        }

        for (var future : futures) {
            try {
                SingleRunOutput output = future.get(PER_STOCK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (output != null) {
                    outputs.add(output);
                    results.add(output.result);
                }
            } catch (TimeoutException e) {
                future.cancel(true);
                log.warn("回测任务超时（{}s），已跳过", PER_STOCK_TIMEOUT_SECONDS);
            } catch (Exception e) {
                log.error("回测任务执行异常: {}", e.getMessage(), e);
            }
        }

        MultiBacktestResult result = new MultiBacktestResult();
        result.setResults(results);
        result.setSummary(calcSummary(results));

        if (!outputs.isEmpty()) {
            fillNavCurves(result, outputs.get(0), request);
        }

        return result;
    }

    private static class SingleRunOutput {
        final MultiBacktestResult.SingleBacktestResult result;
        final List<String> dates;
        final double[] strategyNav;
        final double[] holdNav;

        SingleRunOutput(MultiBacktestResult.SingleBacktestResult result,
                        List<String> dates,
                        double[] strategyNav,
                        double[] holdNav) {
            this.result = result;
            this.dates = dates;
            this.strategyNav = strategyNav;
            this.holdNav = holdNav;
        }
    }

    private SingleRunOutput runSingle(String code, MultiBacktestRequest request) {
        MultiBacktestResult.SingleBacktestResult result = new MultiBacktestResult.SingleBacktestResult();
        result.setCode(code);

        List<HistoryData> raw = historyDataRepository.findByCodeAndDateRange(
                code, request.getStartDate(), request.getEndDate()
        );

        if (raw == null || raw.size() < 20) {
            log.warn("股票 {} 数据不足，无法回测", code);
            result.setStrategyReturn(0);
            result.setHoldReturn(0);
            result.setCagr(0);
            result.setMaxDrawdown(0);
            result.setTradeCount(0);
            result.setWinRate(0);
            return new SingleRunOutput(result, Collections.emptyList(), new double[0], new double[0]);
        }

        Map<String, Double> factorByDate = new HashMap<>();
        List<AdjFactor> factors = adjFactorRepository
                .findByCodeAndTradeDateBetweenOrderByTradeDateAsc(
                        code, request.getStartDate(), request.getEndDate());
        if (factors != null) {
            for (AdjFactor factor : factors) {
                if (factor.getTradeDate() != null
                        && factor.getAdjFactor() != null
                        && factor.getAdjFactor() > 0) {
                    factorByDate.put(factor.getTradeDate(), factor.getAdjFactor());
                }
            }
        }
        if (factorByDate.isEmpty()) {
            throw new IllegalStateException(
                    "股票 " + code + " 缺少复权因子，无法进行复权回测");
        }

        Map<String, StkLimit> limitByDate = new HashMap<>();
        List<StkLimit> limits = stkLimitRepository
                .findByCodeAndTradeDateBetweenOrderByTradeDateAsc(
                        code, request.getStartDate(), request.getEndDate());
        if (limits != null) {
            for (StkLimit limit : limits) {
                if (limit.getTradeDate() != null) {
                    limitByDate.put(limit.getTradeDate(), limit);
                }
            }
        }
        if (limitByDate.isEmpty()) {
            log.warn("股票 {} 在回测区间内没有涨跌停价数据，将回退到旧涨跌停估算", code);
        }

        Bar[] bars = buildAdjustedBars(raw, factorByDate, limitByDate, code);
        List<String> dates = new ArrayList<>(raw.size());
        for (HistoryData h : raw) {
            dates.add(h.getDate());
        }

        List<String> strategyNames = request.getStrategyTypes();
        if (strategyNames == null || strategyNames.isEmpty()) {
            strategyNames = Collections.singletonList("MA_CROSS");
        }
        StrategyType[] strategies = strategyNames.stream()
                .map(StrategyType::valueOf)
                .toArray(StrategyType[]::new);

        String mode = request.getCombinationMode();
        if (mode == null || mode.isEmpty()) {
            mode = "AND";
        }

        SignalGenerator.SignalResult signals = SignalGenerator.generateCombined(strategies, mode, bars);

        if (request.isEnableMarketFilter()) {
            filterByMarketTrend(signals, dates, request);
        }

        double positionRatio = request.getPositionRatio();
        if (positionRatio <= 0 || positionRatio > 1) {
            positionRatio = 1.0;
        }

        double commissionRate = request.getCommissionRate() != null ? request.getCommissionRate() : 0.0003;
        double slippage = request.getSlippage() != null ? request.getSlippage() : 0.001;
        double stampTax = request.getStampTax() != null ? request.getStampTax() : 0.001;

        TradeSimulator.SimulationResult sim = TradeSimulator.simulate(
                bars, signals.buy, signals.sell,
                request.getStopLoss(), request.getTakeProfit(),
                request.getInitialCapital(),
                positionRatio,
                commissionRate,
                slippage,
                stampTax,
                request.getStartDate(), request.getEndDate()
        );

        String stockName = stockBasicRepository.findById(code)
                .map(StockBasic::getName)
                .orElse(code);
        result.setName(stockName);

        result.setStrategyReturn(sim.strategyReturn);
        result.setHoldReturn(sim.holdReturn);
        result.setCagr(sim.cagr);
        result.setMaxDrawdown(sim.maxDrawdown);
        result.setTradeCount(sim.tradeCount);
        result.setWinRate(sim.winRate);
        result.setTrades(sim.trades);
        result.setSignals(sim.signals);
        result.setSharpe(sim.sharpe);
        result.setSortino(sim.sortino);
        result.setCalmar(sim.calmar);
        result.setProfitLossRatio(sim.profitLossRatio);
        result.setAnnualVolatility(sim.annualVolatility);
        result.setDownsideVolatility(sim.downsideVolatility);

        return new SingleRunOutput(result, dates, sim.strategyNav, sim.holdNav);
    }

    /**
     * 将原始行情转换为以区间最后交易日为基准的前复权行情。
     *
     * - OHLC：原始价 × 当日复权因子 / 基准日复权因子
     * - volume：保持原始口径
     * - 涨跌停：用原始开盘价与 stk_limit 的涨停价/跌停价比较
     * - 没有 stk_limit 数据时：退回旧的涨跌幅估算逻辑
     */
    static Bar[] buildAdjustedBars(List<HistoryData> raw,
                                   Map<String, Double> factorByDate,
                                   Map<String, StkLimit> limitByDate,
                                   String code) {
        if (raw == null || raw.isEmpty()) {
            return new Bar[0];
        }

        String baseDate = raw.get(raw.size() - 1).getDate();
        Double baseFactor = factorByDate.get(baseDate);
        if (baseFactor == null || baseFactor <= 0) {
            String latestDate = null;
            for (Map.Entry<String, Double> entry : factorByDate.entrySet()) {
                String date = entry.getKey();
                Double factor = entry.getValue();
                if (date == null || factor == null || factor <= 0
                        || date.compareTo(baseDate) > 0) {
                    continue;
                }
                if (latestDate == null || date.compareTo(latestDate) > 0) {
                    latestDate = date;
                    baseFactor = factor;
                }
            }
        }
        if (baseFactor == null || baseFactor <= 0) {
            throw new IllegalStateException(
                    "股票 " + code + " 缺少基准日复权因子");
        }

        Bar[] bars = new Bar[raw.size()];
        for (int i = 0; i < raw.size(); i++) {
            HistoryData h = raw.get(i);
            Double factor = factorByDate.get(h.getDate());
            if (factor == null || factor <= 0) {
                throw new IllegalStateException(
                        "股票 " + code + " 缺少 " + h.getDate() + " 的复权因子");
            }
            double ratio = factor / baseFactor;

            Bar b = new Bar();
            b.date = h.getDate();
            b.open = safeDouble(h.getOpen()) * ratio;
            b.close = safeDouble(h.getClose()) * ratio;
            b.high = safeDouble(h.getHigh()) * ratio;
            b.low = safeDouble(h.getLow()) * ratio;
            b.volume = safeDouble(h.getVolume());
            b.isSuspended = (b.volume <= 0)
                    || (h.getAmount() != null && h.getAmount() <= 0);
            b.prevClose = (i > 0) ? bars[i - 1].close : b.open;

            StkLimit limit = limitByDate.get(h.getDate());
            if (limit != null
                    && limit.getUpLimit() != null
                    && limit.getDownLimit() != null) {
                // 涨跌停是交易约束，必须使用原始开盘价和真实涨跌停价判断
                double rawOpen = safeDouble(h.getOpen());
                if (rawOpen > 0) {
                    b.isLimitUp = rawOpen >= limit.getUpLimit() - 1e-6;
                    b.isLimitDown = rawOpen <= limit.getDownLimit() + 1e-6;
                }
            } else {
                double limitPct = 0.10;
                if (code.startsWith("688") || code.startsWith("300")) {
                    limitPct = 0.20;
                }
                if (b.prevClose > 0) {
                    double change = (b.close - b.prevClose) / b.prevClose;
                    b.isLimitUp = change >= limitPct - 0.005;
                    b.isLimitDown = change <= -limitPct + 0.005;
                }
            }

            bars[i] = b;
        }
        return bars;
    }

    private void filterByMarketTrend(SignalGenerator.SignalResult signals,
                                     List<String> dates,
                                     MultiBacktestRequest request) {
        String indexCode = request.getMarketIndexCode();
        if (indexCode == null || indexCode.isEmpty()) {
            log.warn("启用大盘过滤器，但 marketIndexCode 为空，跳过过滤");
            return;
        }

        List<HistoryData> indexData = historyDataRepository.findByCodeAndDateRange(
                indexCode, request.getStartDate(), request.getEndDate()
        );

        if (indexData == null || indexData.size() < MARKET_MA_PERIOD) {
            log.warn("大盘指数 {} 数据不足（{} 条），跳过过滤", indexCode,
                    indexData == null ? 0 : indexData.size());
            return;
        }

        Map<String, Double> indexCloseMap = new HashMap<>();
        for (HistoryData h : indexData) {
            indexCloseMap.put(h.getDate(), safeDouble(h.getClose()));
        }

        double[] indexCloses = new double[dates.size()];
        double lastClose = 0;
        for (int i = 0; i < dates.size(); i++) {
            Double close = indexCloseMap.get(dates.get(i));
            if (close != null) {
                lastClose = close;
            }
            indexCloses[i] = lastClose;
        }

        double[] ma = new double[dates.size()];
        for (int i = 0; i < dates.size(); i++) {
            if (i < MARKET_MA_PERIOD - 1) {
                ma[i] = indexCloses[i];
                continue;
            }
            double sum = 0;
            for (int j = i - MARKET_MA_PERIOD + 1; j <= i; j++) {
                sum += indexCloses[j];
            }
            ma[i] = sum / MARKET_MA_PERIOD;
        }

        int filteredCount = 0;
        for (int i = MARKET_MA_PERIOD - 1; i < dates.size(); i++) {
            if (indexCloses[i] < ma[i] && signals.buy[i]) {
                signals.buy[i] = false;
                filteredCount++;
            }
        }

        log.info("大盘过滤器生效：指数 {}，过滤掉 {} 个买入信号（共 {} 天）",
                indexCode, filteredCount, dates.size());
    }

    private void fillNavCurves(MultiBacktestResult result,
                               SingleRunOutput first,
                               MultiBacktestRequest request) {
        if (first == null || first.dates.isEmpty()) return;

        result.setDates(first.dates);

        List<Double> strategyValues = new ArrayList<>(first.strategyNav.length);
        List<Double> holdValues = new ArrayList<>(first.holdNav.length);
        for (double v : first.strategyNav) strategyValues.add(v);
        for (double v : first.holdNav) holdValues.add(v);
        result.setStrategyValues(strategyValues);
        result.setHoldValues(holdValues);

        result.setBenchmarkShValues(calcBenchmarkNav("sh000001", first.dates, request));
        result.setBenchmarkZz500Values(calcBenchmarkNav("sh000905", first.dates, request));
    }

    /**
     * 计算基准净值曲线
     *
     * 从数据库取指数数据，然后调 calcNav 算净值。
     */
    private List<Double> calcBenchmarkNav(String indexCode, List<String> dates, MultiBacktestRequest request) {
        List<HistoryData> indexData = historyDataRepository.findByCodeAndDateRange(
                indexCode, request.getStartDate(), request.getEndDate()
        );
        if (indexData == null || indexData.isEmpty()) return Collections.emptyList();

        Map<String, Double> closeMap = new HashMap<>();
        for (HistoryData h : indexData) {
            closeMap.put(h.getDate(), safeDouble(h.getClose()));
        }

        return calcNav(dates, closeMap);
    }

    /**
     * 🆕 计算净值曲线（包级可见，供测试调用）
     *
     * 逻辑：
     *   - 从 dates 的第一个非缺失日期作为基准（base）
     *   - 缺失日期用前一天净值顶替
     *   - 返回净值列表
     *
     * 测试类 BenchmarkNavTest 直接调这个方法，不抄代码。
     *
     * @param dates    日期列表
     * @param closeMap 日期 → 收盘价
     * @return 净值列表
     */
    static List<Double> calcNav(List<String> dates, Map<String, Double> closeMap) {
        List<Double> nav = new ArrayList<>();
        double base = 0;
        for (String d : dates) {
            Double close = closeMap.get(d);
            if (close == null) {
                nav.add(nav.isEmpty() ? 1.0 : nav.get(nav.size() - 1));
            } else {
                if (base == 0) base = close;
                nav.add(close / base);
            }
        }
        return nav;
    }

    private MultiBacktestResult.Summary calcSummary(List<MultiBacktestResult.SingleBacktestResult> results) {
        MultiBacktestResult.Summary summary = new MultiBacktestResult.Summary();
        if (results.isEmpty()) return summary;

        double sumRet = 0, sumWin = 0;
        MultiBacktestResult.SingleBacktestResult best = null, worst = null;

        for (var r : results) {
            sumRet += r.getStrategyReturn();
            sumWin += r.getWinRate();
            if (best == null || r.getStrategyReturn() > best.getStrategyReturn()) best = r;
            if (worst == null || r.getStrategyReturn() < worst.getStrategyReturn()) worst = r;
        }

        summary.setBestStock(best != null ? best.getCode() : "-");
        summary.setBestReturn(best != null ? best.getStrategyReturn() : 0);
        summary.setWorstStock(worst != null ? worst.getCode() : "-");
        summary.setWorstReturn(worst != null ? worst.getStrategyReturn() : 0);
        summary.setAvgReturn(sumRet / results.size());
        summary.setAvgWinRate(sumWin / results.size());
        return summary;
    }

    private static double safeDouble(Double v) {
        return v == null ? 0 : v;
    }
}
