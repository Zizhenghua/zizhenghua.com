package org.example.service;

import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ParameterOptimizer {

    private static final Logger log = LoggerFactory.getLogger(ParameterOptimizer.class);

    @Autowired
    private MultiBacktestEngine engine;

    /**
     * 网格搜索最大组合数（防止用户传极小步长打挂服务）
     */
    private static final int MAX_COMBOS = 10_000;

    // 网格搜索优化
    public OptimizationResult gridSearch(MultiBacktestRequest baseRequest,
                                         String paramName,
                                         double min, double max, double step) {
        if (step <= 0) {
            throw new IllegalArgumentException("step 必须 > 0");
        }
        if (min > max) {
            throw new IllegalArgumentException("min 不能大于 max");
        }

        // ===== 用整数索引，避免浮点累加误差 =====
        int steps = (int) Math.floor((max - min) / step);
        long totalCombos = (long) steps + 1;
        if (totalCombos > MAX_COMBOS) {
            throw new IllegalArgumentException(
                    String.format("参数组合数过多（%d），上限 %d。请减小范围或增大步长。",
                            totalCombos, MAX_COMBOS)
            );
        }

        List<ParamResult> results = new ArrayList<>((int) totalCombos);
        MultiBacktestResult bestResult = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        double bestValue = min;

        for (int i = 0; i <= steps; i++) {
            double value = min + i * step;

            MultiBacktestRequest req = cloneRequest(baseRequest);
            setParameter(req, paramName, value);

            MultiBacktestResult result = engine.run(req);
            double score = calcScore(result);

            ParamResult pr = new ParamResult();
            pr.setParamValue(value);
            pr.setScore(score);
            pr.setResult(result);
            results.add(pr);

            if (score > bestScore) {
                bestScore = score;
                bestValue = value;
                bestResult = result;
            }
        }

        OptimizationResult optResult = new OptimizationResult();
        optResult.setBestParamValue(bestValue);
        optResult.setBestResult(bestResult);
        optResult.setAllResults(results);
        return optResult;
    }

    private double calcScore(MultiBacktestResult result) {
        if (result == null || result.getResults() == null || result.getResults().isEmpty()) return 0;
        var r = result.getResults().get(0);
        return r.getStrategyReturn() + r.getWinRate() * 2 - r.getMaxDrawdown();
    }

    private void setParameter(MultiBacktestRequest req, String paramName, double value) {
        switch (paramName) {
            case "stopLoss" -> req.setStopLoss(value);
            case "takeProfit" -> req.setTakeProfit(value);
            case "positionRatio" -> req.setPositionRatio(value);
            default -> throw new IllegalArgumentException("不支持的参数名: " + paramName);
        }
    }

    private MultiBacktestRequest cloneRequest(MultiBacktestRequest original) {
        MultiBacktestRequest req = new MultiBacktestRequest();
        req.setCodes(original.getCodes());
        req.setStartDate(original.getStartDate());
        req.setEndDate(original.getEndDate());
        req.setStrategyTypes(original.getStrategyTypes());
        req.setCombinationMode(original.getCombinationMode());
        req.setPositionRatio(original.getPositionRatio());
        req.setStopLoss(original.getStopLoss());
        req.setTakeProfit(original.getTakeProfit());
        req.setInitialCapital(original.getInitialCapital());
        req.setEnableMarketFilter(original.isEnableMarketFilter());
        req.setMarketIndexCode(original.getMarketIndexCode());
        req.setCommissionRate(original.getCommissionRate());
        req.setSlippage(original.getSlippage());
        req.setStampTax(original.getStampTax());
        return req;
    }

    // ===== 内部类 =====
    public static class ParamResult {
        private double paramValue;
        private double score;
        private MultiBacktestResult result;

        public double getParamValue() { return paramValue; }
        public void setParamValue(double paramValue) { this.paramValue = paramValue; }
        public double getScore() { return score; }
        public void setScore(double score) { this.score = score; }
        public MultiBacktestResult getResult() { return result; }
        public void setResult(MultiBacktestResult result) { this.result = result; }
    }

    public static class OptimizationResult {
        private double bestParamValue;
        private MultiBacktestResult bestResult;
        private List<ParamResult> allResults;

        public double getBestParamValue() { return bestParamValue; }
        public void setBestParamValue(double bestParamValue) { this.bestParamValue = bestParamValue; }
        public MultiBacktestResult getBestResult() { return bestResult; }
        public void setBestResult(MultiBacktestResult bestResult) { this.bestResult = bestResult; }
        public List<ParamResult> getAllResults() { return allResults; }
        public void setAllResults(List<ParamResult> allResults) { this.allResults = allResults; }
    }
}
