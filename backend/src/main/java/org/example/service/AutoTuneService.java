package org.example.service;

import org.example.dto.*;
import org.example.service.backtest.MultiBacktestEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
public class AutoTuneService {

    private static final Logger log = LoggerFactory.getLogger(AutoTuneService.class);

    @Autowired
    private MultiBacktestEngine engine;

    /**
     * 共享线程池（见 AsyncConfig）
     *
     * 为什么不再用 Executors.newFixedThreadPool：
     *   1. 每次调用都 new，线程池泄漏
     *   2. AutoTuneService 并行度 × MultiBacktestEngine 并行度 = 嵌套，DB 连接耗尽
     *   3. 改成共享 Bean 后，线程数可控
     */
    @Autowired
    @Qualifier("autoTuneExecutor")
    private ThreadPoolTaskExecutor executor;

    /**
     * 单个参数组合的最大等待时间（秒），超时则跳过该组合
     */
    private static final long PER_COMBO_TIMEOUT_SECONDS = 30;

    /**
     * 参数组合数上限
     * 超过这个值直接拒绝，防止用户传极小步长打挂服务
     */
    private static final int MAX_COMBOS = 10_000;

    public AutoTuneResult runTune(AutoTuneRequest request) {
        // ===== 参数校验 =====
        if (request.getCodes() == null || request.getCodes().isEmpty()) {
            throw new IllegalArgumentException("codes 不能为空");
        }
        if (request.getStrategyType() == null || request.getStrategyType().isEmpty()) {
            throw new IllegalArgumentException("strategyType 不能为空");
        }
        if (request.getStepStopLoss() <= 0) {
            throw new IllegalArgumentException("stepStopLoss 必须 > 0");
        }
        if (request.getStepTakeProfit() <= 0) {
            throw new IllegalArgumentException("stepTakeProfit 必须 > 0");
        }
        if (request.getMinStopLoss() > request.getMaxStopLoss()) {
            throw new IllegalArgumentException("minStopLoss 不能大于 maxStopLoss");
        }
        if (request.getMinTakeProfit() > request.getMaxTakeProfit()) {
            throw new IllegalArgumentException("minTakeProfit 不能大于 maxTakeProfit");
        }

        // ===== 计算组合数（用整数索引，避免浮点累加误差） =====
        int slSteps = (int) Math.floor(
                (request.getMaxStopLoss() - request.getMinStopLoss()) / request.getStepStopLoss()
        );
        int tpSteps = (int) Math.floor(
                (request.getMaxTakeProfit() - request.getMinTakeProfit()) / request.getStepTakeProfit()
        );

        long totalCombos = (long) (slSteps + 1) * (tpSteps + 1);
        if (totalCombos > MAX_COMBOS) {
            throw new IllegalArgumentException(
                    String.format("参数组合数过多（%d），上限 %d。请减小范围或增大步长。",
                            totalCombos, MAX_COMBOS)
            );
        }

        // ===== 收集所有参数组合 =====
        List<double[]> combos = new ArrayList<>((int) totalCombos);
        for (int i = 0; i <= slSteps; i++) {
            double sl = request.getMinStopLoss() + i * request.getStepStopLoss();
            for (int j = 0; j <= tpSteps; j++) {
                double tp = request.getMinTakeProfit() + j * request.getStepTakeProfit();
                combos.add(new double[]{sl, tp});
            }
        }

        if (combos.isEmpty()) {
            log.warn("[AutoTune] 参数组合为空，直接返回空结果");
            AutoTuneResult empty = new AutoTuneResult();
            empty.setAllResults(Collections.emptyList());
            return empty;
        }

        log.info("[AutoTune] 开始寻优：组合数={}, 单组合超时={}s",
                combos.size(), PER_COMBO_TIMEOUT_SECONDS);

        int successCount = 0;
        int failCount = 0;
        int timeoutCount = 0;

        try {
            // 用共享线程池，不再 new
            List<CompletableFuture<AutoTuneResult.TuneResult>> futures = combos.stream()
                    .map(combo -> CompletableFuture.supplyAsync(
                            () -> runOne(combo[0], combo[1], request),
                            executor
                    ))
                    .toList();

            List<AutoTuneResult.TuneResult> results = new ArrayList<>();
            for (CompletableFuture<AutoTuneResult.TuneResult> f : futures) {
                try {
                    AutoTuneResult.TuneResult tr = f.get(PER_COMBO_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    if (tr != null) {
                        results.add(tr);
                        successCount++;
                    } else {
                        failCount++;
                    }
                } catch (java.util.concurrent.TimeoutException e) {
                    f.cancel(true);
                    timeoutCount++;
                    log.warn("[AutoTune] 组合执行超时（{}s），已跳过", PER_COMBO_TIMEOUT_SECONDS);
                } catch (Exception e) {
                    failCount++;
                    log.error("[AutoTune] 组合执行异常: {}", e.getMessage(), e);
                }
            }

            log.info("[AutoTune] 执行完成：成功={}, 失败={}, 超时={}",
                    successCount, failCount, timeoutCount);

            // ===== 排序 =====
            results.sort((a, b) -> {
                if ("RETURN".equalsIgnoreCase(request.getOptimizeTarget())) {
                    return Double.compare(b.getStrategyReturn(), a.getStrategyReturn());
                } else {
                    double sharpeA = a.getStrategyReturn() / (a.getMaxDrawdown() + 1);
                    double sharpeB = b.getStrategyReturn() / (b.getMaxDrawdown() + 1);
                    return Double.compare(sharpeB, sharpeA);
                }
            });

            AutoTuneResult finalResult = new AutoTuneResult();
            if (!results.isEmpty()) {
                finalResult.setBest(results.get(0));
                log.info("[AutoTune] 最佳参数：止损={}, 止盈={}, 收益={}%, 胜率={}%, 回撤={}%",
                        results.get(0).getStopLoss(),
                        results.get(0).getTakeProfit(),
                        String.format("%.2f", results.get(0).getStrategyReturn()),
                        String.format("%.2f", results.get(0).getWinRate()),
                        String.format("%.2f", results.get(0).getMaxDrawdown()));
            }
            finalResult.setAllResults(results);
            return finalResult;

        } finally {
            // 共享线程池不 shutdown，由 Spring 管理
            // 但提交的任务可能还没跑完，这里不需要主动中断（Spring 关闭时会处理）
        }
    }

    /**
     * 跑一组 (stopLoss, takeProfit)，失败返回 null
     */
    private AutoTuneResult.TuneResult runOne(double sl, double tp, AutoTuneRequest request) {
        try {
            MultiBacktestRequest btReq = new MultiBacktestRequest();
            btReq.setCodes(request.getCodes());
            btReq.setStartDate(request.getStartDate());
            btReq.setEndDate(request.getEndDate());
            btReq.setStrategyTypes(Collections.singletonList(request.getStrategyType()));
            btReq.setCombinationMode("OR");
            btReq.setPositionRatio(request.getPositionRatio());
            btReq.setStopLoss(sl);
            btReq.setTakeProfit(tp);
            btReq.setInitialCapital(1000000);
            btReq.setEnableMarketFilter(false);
            btReq.setCommissionRate(0.0003);
            btReq.setSlippage(0.001);
            btReq.setStampTax(0.001);

            MultiBacktestResult result = engine.run(btReq);
            if (result == null || result.getResults() == null || result.getResults().isEmpty()) {
                return null;
            }

            MultiBacktestResult.SingleBacktestResult single = result.getResults().get(0);

            AutoTuneResult.TuneResult tr = new AutoTuneResult.TuneResult();
            tr.setStopLoss(sl);
            tr.setTakeProfit(tp);
            tr.setStrategyReturn(single.getStrategyReturn());
            tr.setWinRate(single.getWinRate());
            tr.setMaxDrawdown(single.getMaxDrawdown());
            tr.setTradeCount(single.getTradeCount());
            return tr;
        } catch (Exception e) {
            log.error("[AutoTune] 组合 sl={}, tp={} 执行失败: {}", sl, tp, e.getMessage(), e);
            return null;
        }
    }
}
