package org.example.service;

import org.example.dto.StockFactorScore;
import org.example.model.FinIndicator;
import org.example.model.StockRealtime;
import org.example.repository.FinIndicatorRepository;
import org.example.repository.StockRealtimeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class MultiFactorService {

    private static final Logger log = LoggerFactory.getLogger(MultiFactorService.class);

    @Autowired
    private StockRealtimeRepository realtimeRepository;

    @Autowired
    private FinIndicatorRepository finIndicatorRepository;

    // 因子权重配置
    private static final Map<String, Double> WEIGHTS = Map.of(
            "volumeRatio", 0.15,
            "turnover", 0.15,
            "changePercent", 0.10,
            "roe", 0.25,
            "grossProfitMargin", 0.20,
            "debtToAssets", 0.15
    );

    /** 🆕 IN 查询分批大小，避免单次 IN 元素过多 */
    private static final int BATCH_SIZE = 1000;

    public List<StockFactorScore> rankStocks(int topN) {
        long start = System.currentTimeMillis();

        List<StockRealtime> allStocks = realtimeRepository.findAll();
        if (allStocks.isEmpty()) {
            log.warn("[MultiFactor] realtime 表为空，返回空结果");
            return Collections.emptyList();
        }

        // 🆕 批量查询：一次性拿到所有股票的最新一期财报，避免 N+1
        List<String> codes = allStocks.stream()
                .map(StockRealtime::getCode)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        Map<String, FinIndicator> latestFinMap = new HashMap<>();
        if (!codes.isEmpty()) {
            // 分批查询，每批 BATCH_SIZE 个 code
            for (int i = 0; i < codes.size(); i += BATCH_SIZE) {
                List<String> batch = codes.subList(i, Math.min(i + BATCH_SIZE, codes.size()));
                try {
                    List<FinIndicator> latestFins = finIndicatorRepository.findLatestByCodes(batch);
                    for (FinIndicator f : latestFins) {
                        if (f != null && f.getCode() != null) {
                            latestFinMap.put(f.getCode(), f);
                        }
                    }
                } catch (Exception e) {
                    log.error("[MultiFactor] 批量查询财报失败，batch=[{}-{}]: {}",
                            i, i + batch.size(), e.getMessage(), e);
                }
            }
        }

        log.info("[MultiFactor] 实时行情 {} 条，匹配到财报 {} 条，查询耗时 {} ms",
                allStocks.size(), latestFinMap.size(), System.currentTimeMillis() - start);

        // 打分
        List<StockFactorScore> results = new ArrayList<>();
        for (StockRealtime stock : allStocks) {
            if (stock == null || stock.getCode() == null) continue;

            FinIndicator fin = latestFinMap.get(stock.getCode());
            if (fin == null) continue;

            double score = calculateScore(stock, fin);
            results.add(new StockFactorScore(
                    stock.getCode(),
                    stock.getName(),
                    score,
                    stock.getLatestPrice(),
                    stock.getChangePercent(),
                    fin.getRoe(),
                    fin.getGrossProfitMargin(),
                    fin.getDebtToAssets()
            ));
        }

        return results.stream()
                .sorted((a, b) -> Double.compare(b.getTotalScore(), a.getTotalScore()))
                .limit(topN)
                .collect(Collectors.toList());
    }

    /**
     * 计算综合得分
     *
     * 改动：
     *   1. 所有 realtime 字段判空，null 按 0 处理，避免 NPE
     *   2. 权重统一从 WEIGHTS 读，不再硬编码
     */
    private double calculateScore(StockRealtime stock, FinIndicator fin) {
        // 实时行情字段（可能为 null）
        double volumeRatio = safeDouble(stock.getVolumeRatio());
        double turnover = safeDouble(stock.getTurnover());
        double changePercent = safeDouble(stock.getChangePercent());

        // 归一化到 [0, 1]
        double volumeRatioScore = clamp(volumeRatio / 10.0, 0, 1);
        double turnoverScore = clamp(turnover / 20.0, 0, 1);
        double changeScore = clamp((changePercent + 10) / 20.0, 0, 1);

        // 财务字段（可能为 null）
        double roe = fin.getRoe() != null ? fin.getRoe() : 0;
        double gross = fin.getGrossProfitMargin() != null ? fin.getGrossProfitMargin() : 0;
        double debt = fin.getDebtToAssets() != null ? fin.getDebtToAssets() : 0;

        double roeScore = clamp(roe / 30.0, 0, 1);
        double grossScore = clamp(gross / 100.0, 0, 1);
        // 负债率越低越好：1 - debt/100
        double debtScore = clamp(1 - debt / 100.0, 0, 1);

        return volumeRatioScore * WEIGHTS.get("volumeRatio")
                + turnoverScore * WEIGHTS.get("turnover")
                + changeScore * WEIGHTS.get("changePercent")
                + roeScore * WEIGHTS.get("roe")
                + grossScore * WEIGHTS.get("grossProfitMargin")
                + debtScore * WEIGHTS.get("debtToAssets");
    }

    /**
     * BigDecimal / Double 安全转 double
     * null 或 NaN / Infinity 返回 0
     */
    private double safeDouble(Number n) {
        if (n == null) return 0;
        double v = n.doubleValue();
        return Double.isNaN(v) || Double.isInfinite(v) ? 0 : v;
    }

    /**
     * 把 v 限制在 [min, max]
     */
    private double clamp(double v, double min, double max) {
        if (Double.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }
}