package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.model.FinIndicator;
import org.example.model.StockBasic;
import org.example.repository.FinIndicatorRepository;
import org.example.repository.StockBasicRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Tag(name = "财务", description = "财务指标")
@RestController
@RequestMapping("/api/fin")
public class FinIndicatorController {

    /** 🆕 单次返回行数上限 */
    private static final int MAX_LINES = 6000;

    @Autowired
    private FinIndicatorRepository repository;

    @Autowired
    private StockBasicRepository stockBasicRepository;

    private Double cleanNaN(Double val) {
        return (val != null && Double.isNaN(val)) ? null : val;
    }

    @Operation(
            summary = "最新财务指标",
            description = """
                    返回指定股票最新一期财务指标。
                    
                    **注意单位**：
                    - `revenue`（营业收入）：万元
                    - `netProfit`（净利润）：万元
                    - `eps`/`bps`/`operatingCashPerShare`：元
                    - 比率类（roe、netProfitMargin 等）：%
                    """
    )
    @GetMapping("/latest/{code}")
    @Cacheable(value = "finLatest", key = "#code", condition = "#refresh == false")
    public Map<String, Object> getLatest(
            @Parameter(description = "股票代码", example = "600519")
            @PathVariable String code,
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        FinIndicator fin = repository.findFirstByCodeOrderByEndDateDesc(code);
        if (fin == null) return Collections.emptyMap();
        String name = stockBasicRepository.findById(code)
                .map(StockBasic::getName).orElse("未知");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", fin.getCode());
        result.put("name", name);
        result.put("endDate", fin.getEndDate());
        result.put("roe", cleanNaN(fin.getRoe()));
        result.put("netProfitMargin", cleanNaN(fin.getNetProfitMargin()));
        result.put("eps", cleanNaN(fin.getEps()));
        result.put("debtToAssets", cleanNaN(fin.getDebtToAssets()));
        result.put("netProfit", cleanNaN(fin.getNetProfit()));
        result.put("revenue", cleanNaN(fin.getRevenue()));
        result.put("bps", cleanNaN(fin.getBps()));
        result.put("operatingCashPerShare", cleanNaN(fin.getOperatingCashPerShare()));
        result.put("grossProfitMargin", cleanNaN(fin.getGrossProfitMargin()));
        result.put("updateTime", fin.getUpdateTime());
        return result;
    }

    @Operation(
            summary = "财务历史",
            description = "返回指定股票最近 N 期财务指标，按报告期降序。"
    )
    @GetMapping("/history/{code}")
    @Cacheable(value = "finHistory", key = "#code + '_' + #n", condition = "#refresh == false")
    public List<FinIndicator> getHistory(
            @Parameter(description = "股票代码", example = "600519")
            @PathVariable String code,
            @Parameter(description = "返回期数", example = "8")
            @RequestParam(defaultValue = "8") int n,
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        // 🆕 期数上限
        if (n > MAX_LINES) n = MAX_LINES;
        if (n < 1) n = 8;

        Pageable pageable = PageRequest.of(0, n);
        return repository.findRecentByCode(code, pageable);
    }

    @Operation(
            summary = "ROE 排名",
            description = """
                    返回最新一期 ROE 大于指定值的股票，按 ROE 降序。
                    
                    **返回条数**：默认 20，最大 6000
                    """
    )
    @GetMapping("/top/roe")
    @Cacheable(value = "finTopRoe", key = "#limit + '_' + #minRoe", condition = "#refresh == false")
    public List<FinIndicator> getTopByRoe(
            @Parameter(description = "返回条数", example = "20")
            @RequestParam(defaultValue = "20") int limit,
            @Parameter(description = "最小 ROE（%）", example = "0")
            @RequestParam(defaultValue = "0") double minRoe,
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        // 🆕 上限 6000
        if (limit > MAX_LINES) limit = MAX_LINES;
        if (limit < 1) limit = 20;

        Pageable pageable = PageRequest.of(0, limit);
        return repository.findTopByRoe(minRoe, pageable);
    }
}
