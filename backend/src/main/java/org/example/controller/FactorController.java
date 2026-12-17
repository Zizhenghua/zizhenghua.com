package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "多因子", description = "多因子综合排名")
@RestController
@RequestMapping("/api/factor")
public class FactorController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Operation(
            summary = "多因子综合排名",
            description = """
                    返回多因子综合得分排名。缓存 60 秒。
                    
                    **打分公式**：
                    - 量比（15%）
                    - 换手率（15%）
                    - 涨跌幅（10%）
                    - ROE（30%）
                    - 净利率（20%）
                    - 资产负债率（10%）
                    
                    **注意单位**：
                    - `changePercent`/`turnover`：百分数
                    - `roe`/`netProfitMargin`/`debtToAssets`：%
                    """
    )
    @GetMapping("/ranking")
    @Cacheable(value = "factorRanking", key = "#topN", condition = "#refresh == false")
    public List<Map<String, Object>> getRanking(
            @Parameter(description = "返回条数（1-500）", example = "20")
            @RequestParam(defaultValue = "20") int topN,
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {

        int limit = Math.max(1, Math.min(topN, 500));

        String sql = """
            WITH latest_fin AS (
                SELECT DISTINCT ON (clean_code)
                    REPLACE(REPLACE(REPLACE("代码", '.SH', ''), '.SZ', ''), '.BJ', '') AS clean_code,
                    roe, net_profit_margin, debt_to_assets
                FROM fin_indicator
                ORDER BY clean_code, end_date DESC
            ),
            scored AS (
                SELECT
                    r."代码" AS code,
                    r."名称" AS name,
                    r."量比" AS volume_ratio,
                    r."换手率" AS turnover,
                    r."涨跌幅" AS change_percent,
                    COALESCE(f.roe, 0) AS roe,
                    COALESCE(f.net_profit_margin, 0) AS net_profit_margin,
                    COALESCE(f.debt_to_assets, 0) AS debt_to_assets,
                    (
                        LEAST(COALESCE(r."量比", 0) / 5.0, 1.0) * 0.15
                      + LEAST(COALESCE(r."换手率", 0) / 10.0, 1.0) * 0.15
                      + LEAST(GREATEST(COALESCE(r."涨跌幅", 0) / 10.0, -1.0), 1.0) * 0.10
                      + LEAST(GREATEST(COALESCE(f.roe, 0) / 30.0, 0.0), 1.0) * 0.30
                      + LEAST(GREATEST(COALESCE(f.net_profit_margin, 0) / 50.0, 0.0), 1.0) * 0.20
                      + LEAST(GREATEST((100 - COALESCE(f.debt_to_assets, 0)) / 100.0, 0.0), 1.0) * 0.10
                    ) AS total_score
                FROM realtime r
                LEFT JOIN latest_fin f ON r."代码" = f.clean_code
                WHERE r."量比" IS NOT NULL
                  AND r."换手率" IS NOT NULL
                  AND r."名称" NOT LIKE '%指数%'
            )
            SELECT * FROM scored
            ORDER BY total_score DESC
            LIMIT ?
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", rs.getString("code"));
            item.put("name", rs.getString("name"));
            item.put("changePercent", rs.getDouble("change_percent"));
            item.put("volumeRatio", rs.getDouble("volume_ratio"));
            item.put("turnover", rs.getDouble("turnover"));
            item.put("roe", rs.getDouble("roe"));
            item.put("netProfitMargin", rs.getDouble("net_profit_margin"));
            item.put("debtToAssets", rs.getDouble("debt_to_assets"));
            item.put("totalScore", rs.getDouble("total_score"));
            return item;
        }, limit);
    }
}