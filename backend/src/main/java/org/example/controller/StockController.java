package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.dto.DailyBasicDto;
import org.example.dto.HistoryDataDto;
import org.example.dto.StockFilterRequest;
import org.example.model.DailyBasic;
import org.example.model.HistoryData;
import org.example.model.StockRealtime;
import org.example.repository.DailyBasicRepository;
import org.example.repository.HistoryDataRepository;
import org.example.repository.StockRealtimeRepository;
import org.example.util.DtoConverter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@Tag(name = "个股", description = "个股行情、K线、PE/PB、选股")
@RestController
@RequestMapping("/api/stock")
public class StockController {

    /** 🆕 单次返回行数上限 */
    private static final int MAX_LINES = 6000;

    @Autowired
    private StockRealtimeRepository repository;

    @Autowired
    private HistoryDataRepository historyDataRepository;

    @Autowired
    private DailyBasicRepository dailyBasicRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Operation(
            summary = "涨幅榜",
            description = "返回涨幅前 20 的股票（排除指数）。缓存 60 秒。"
    )
    @GetMapping("/ranking")
    @Cacheable(value = "stockRanking", condition = "#refresh == false")
    public List<Map<String, Object>> getStockRanking(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<StockRealtime> stocks = repository.findTop20ByOrderByChangePercentDescExcludeIndex();
        List<Map<String, Object>> list = new ArrayList<>();
        for (StockRealtime s : stocks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", s.getCode());
            item.put("name", s.getName());
            item.put("latestPrice", s.getLatestPrice());
            item.put("changePercent", s.getChangePercent());
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "跌幅榜",
            description = "返回跌幅前 20 的股票（排除指数）。缓存 60 秒。"
    )
    @GetMapping("/losers")
    @Cacheable(value = "stockLosers", condition = "#refresh == false")
    public List<Map<String, Object>> getLosers(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<StockRealtime> stocks = repository.findTop20ByOrderByChangePercentAscExcludeIndex();
        List<Map<String, Object>> list = new ArrayList<>();
        for (StockRealtime s : stocks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", s.getCode());
            item.put("name", s.getName());
            item.put("latestPrice", s.getLatestPrice());
            item.put("changePercent", s.getChangePercent());
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "换手率榜",
            description = "返回换手率前 20 的股票（排除指数）。缓存 60 秒。turnover 单位：百分数。"
    )
    @GetMapping("/turnover-ranking")
    @Cacheable(value = "stockTurnoverRanking", condition = "#refresh == false")
    public List<Map<String, Object>> getTurnoverRanking(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<Object[]> rows = repository.findTop20ByTurnoverExcludeIndex();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("turnover", row[4]);
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "多条件选股",
            description = """
                    按技术面 + 财务面条件筛选股票。不缓存。
                    
                    **注意单位**：
                    - `minTurnover`：换手率（%）
                    - `minAmount`：成交额（元）
                    - `minMarketCap`：总市值（万元）
                    - `minRoe`/`minGrossMargin`/`maxDebtToAssets`：财务指标（%）
                    
                    **返回单位**：
                    - `turnover`：百分数（0.61 = 0.61%）
                    - `amount`：元
                    - `marketCap`：亿元
                    
                    **返回条数**：默认 100，最大 6000
                    """
    )
    @PostMapping("/filter")
    public List<Map<String, Object>> filterStocks(
            @Parameter(description = "筛选条件")
            @RequestBody StockFilterRequest request) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT ");
        sql.append("  r.\"代码\", r.\"名称\", r.\"最新价\", r.\"涨跌幅\", r.\"振幅\", ");
        sql.append("  r.\"换手率\", r.\"量比\", r.\"成交额\", r.\"总市值\" ");
        sql.append("FROM realtime r ");
        sql.append("LEFT JOIN ( ");
        sql.append("  SELECT DISTINCT ON (\"代码\") ");
        sql.append("    REPLACE(REPLACE(REPLACE(\"代码\", '.SH', ''), '.SZ', ''), '.BJ', '') AS clean_code, ");
        sql.append("    roe, gross_profit_margin, debt_to_assets ");
        sql.append("  FROM fin_indicator ");
        sql.append("  ORDER BY \"代码\", end_date DESC ");
        sql.append(") f ON r.\"代码\" = f.clean_code ");
        sql.append("WHERE 1=1 ");

        if (request.getMinTurnover() != null) {
            sql.append("AND r.\"换手率\" > :minTurnover ");
        }
        if (request.getMinVolumeRatio() != null) {
            sql.append("AND r.\"量比\" > :minVolumeRatio ");
        }
        if (request.getMinAmount() != null) {
            sql.append("AND r.\"成交额\" > :minAmount ");
        }
        if (request.getMinChangePercent() != null) {
            sql.append("AND r.\"涨跌幅\" > :minChangePercent ");
        }
        if (request.getMinAmplitude() != null) {
            sql.append("AND r.\"振幅\" > :minAmplitude ");
        }
        if (request.getMinMarketCap() != null) {
            sql.append("AND r.\"总市值\" > :minMarketCap ");
        }
        if (request.getMinRoe() != null) {
            sql.append("AND f.roe > :minRoe ");
        }
        if (request.getMinGrossMargin() != null) {
            sql.append("AND f.gross_profit_margin > :minGrossMargin ");
        }
        if (request.getMaxDebtToAssets() != null) {
            sql.append("AND f.debt_to_assets < :maxDebtToAssets ");
        }

        String sortBy = request.getSortBy();
        String sortOrder = request.getSortOrder();
        if (sortBy != null && !sortBy.isEmpty()) {
            String column = mapSortField(sortBy);
            if (column != null) {
                sql.append("ORDER BY r.").append(column);
                if ("desc".equalsIgnoreCase(sortOrder)) {
                    sql.append(" DESC");
                } else {
                    sql.append(" ASC");
                }
            }
        }

        // 🆕 加 limit（默认 100，最大 6000）
        int limit = request.getLimit() != null ? request.getLimit() : 100;
        if (limit > MAX_LINES) limit = MAX_LINES;
        if (limit < 1) limit = 100;
        sql.append(" LIMIT ").append(limit);

        Query query = entityManager.createNativeQuery(sql.toString());

        if (request.getMinTurnover() != null) query.setParameter("minTurnover", request.getMinTurnover());
        if (request.getMinVolumeRatio() != null) query.setParameter("minVolumeRatio", request.getMinVolumeRatio());
        if (request.getMinAmount() != null) query.setParameter("minAmount", request.getMinAmount());
        if (request.getMinChangePercent() != null) query.setParameter("minChangePercent", request.getMinChangePercent());
        if (request.getMinAmplitude() != null) query.setParameter("minAmplitude", request.getMinAmplitude());
        if (request.getMinMarketCap() != null) query.setParameter("minMarketCap", request.getMinMarketCap());
        if (request.getMinRoe() != null) query.setParameter("minRoe", request.getMinRoe());
        if (request.getMinGrossMargin() != null) query.setParameter("minGrossMargin", request.getMinGrossMargin());
        if (request.getMaxDebtToAssets() != null) query.setParameter("maxDebtToAssets", request.getMaxDebtToAssets());

        List<Object[]> rows = query.getResultList();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("amplitude", row[4]);
            item.put("turnover", row[5]);
            item.put("volumeRatio", row[6]);
            item.put("amount", row[7]);
            item.put("marketCap", row[8]);
            result.add(item);
        }
        return result;
    }

    @Operation(
            summary = "个股 K 线",
            description = """
                    返回指定股票的日线数据。
                    
                    **注意单位（统一口径）**：
                    - `open` / `close` / `high` / `low`：元
                    - `volume`：股
                    - `amount`：元
                    - `turnover`：**百分数**（0.61 = 0.61%），已从数据库的小数转换
                    
                    **参数**：
                    - `startDate`：起始日期（YYYY-MM-DD），默认最近 3 年
                    - `endDate`：结束日期（YYYY-MM-DD），默认今天
                    
                    **限制**：最多 10 年，单次最多 6000 行
                    """
    )
    @GetMapping("/detail/{code}")
    public List<HistoryDataDto> getStockDetail(
            @Parameter(description = "股票代码", example = "600519")
            @PathVariable String code,
            @Parameter(description = "起始日期（YYYY-MM-DD）")
            @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期（YYYY-MM-DD）")
            @RequestParam(required = false) String endDate) {

        LocalDate now = LocalDate.now();
        if (endDate == null) endDate = now.toString();
        if (startDate == null) startDate = now.minusYears(3).toString();

        // 校验日期格式
        LocalDate start, end;
        try {
            start = LocalDate.parse(startDate);
            end = LocalDate.parse(endDate);
        } catch (Exception e) {
            throw new IllegalArgumentException("日期格式错误，应为 YYYY-MM-DD");
        }

        if (start.isAfter(end)) {
            throw new IllegalArgumentException("startDate 不能晚于 endDate");
        }

        // 🆕 最多 10 年
        if (start.plusYears(10).isBefore(end)) {
            start = end.minusYears(10);
        }

        List<HistoryData> raw = historyDataRepository.findByCodeAndDateRange(
                code, start.toString(), end.toString()
        );

        // 🆕 单次最多 6000 行（取最近的）
        if (raw.size() > MAX_LINES) {
            raw = raw.subList(raw.size() - MAX_LINES, raw.size());
        }

        // 转成 DTO，并把 turnover 从「小数」统一为「百分数」
        List<HistoryDataDto> result = new ArrayList<>(raw.size());
        for (HistoryData h : raw) {
            HistoryDataDto dto = new HistoryDataDto();
            dto.setCode(h.getCode());
            dto.setDate(h.getDate());
            dto.setOpen(h.getOpen());
            dto.setClose(h.getClose());
            dto.setHigh(h.getHigh());
            dto.setLow(h.getLow());
            dto.setVolume(h.getVolume());
            dto.setTurnover(DtoConverter.decimalToPct(h.getTurnover()));   // 关键转换
            dto.setAmount(h.getAmount());
            result.add(dto);
        }
        return result;
    }

    @Operation(
            summary = "个股实时行情",
            description = """
                    返回指定股票的最新行情。
                    
                    **注意单位**：
                    - 换手率：百分数（0.08 = 0.08%）
                    - 总市值：亿元（15982.29 = 1.6 万亿）
                    """
    )
    @GetMapping("/realtime/{code}")
    public Map<String, Object> getRealtime(
            @Parameter(description = "股票代码", example = "600519")
            @PathVariable String code) {
        return repository.findById(code)
                .map(s -> {
                    if (s.getName() != null && s.getName().contains("指数")) {
                        return Collections.<String, Object>emptyMap();
                    }

                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", s.getCode());
                    m.put("name", s.getName());
                    m.put("latestPrice", cleanNaN(s.getLatestPrice()));
                    m.put("prevClose", cleanNaN(s.getPrevClose()));
                    m.put("changePercent", cleanNaN(s.getChangePercent()));
                    m.put("volume", cleanNaN(s.getVolume()));
                    m.put("amount", cleanNaN(s.getAmount()));
                    m.put("turnover", cleanNaN(s.getTurnover()));
                    m.put("volumeRatio", cleanNaN(s.getVolumeRatio()));
                    m.put("amplitude", cleanNaN(s.getAmplitude()));
                    m.put("marketCap", cleanNaN(s.getMarketCap()));
                    m.put("updateTime", s.getUpdateTime());
                    return m;
                })
                .orElse(Collections.emptyMap());
    }

    @Operation(
            summary = "个股 PE/PB",
            description = """
                    返回指定股票最新一期的估值指标。
                    
                    **注意单位（统一口径）**：
                    - `pe` / `peTtm` / `pb` / `ps`：倍数
                    - `totalMv` / `circMv`：**亿元**（15982.29 = 1.6 万亿）
                    - `date`：**ISO 格式**（2026-08-27）
                    """
    )
    @GetMapping("/basic/{code}")
    public DailyBasicDto getBasic(
            @Parameter(description = "股票代码", example = "600519")
            @PathVariable String code) {
        DailyBasic basic = dailyBasicRepository.findLatestByCode(code);
        if (basic == null) {
            return null;
        }

        DailyBasicDto dto = new DailyBasicDto();
        dto.setCode(basic.getCode());
        dto.setDate(formatDate(basic.getDate()));
        dto.setPe(cleanNaN(basic.getPe()));
        dto.setPeTtm(cleanNaN(basic.getPeTtm()));
        dto.setPb(cleanNaN(basic.getPb()));
        dto.setPs(cleanNaN(basic.getPs()));
        dto.setTotalMv(DtoConverter.wanToYi(cleanNaN(basic.getTotalMv())));
        dto.setCircMv(DtoConverter.wanToYi(cleanNaN(basic.getCircMv())));
        return dto;
    }

    private Double cleanNaN(Double val) {
        return (val != null && Double.isNaN(val)) ? null : val;
    }

    private String mapSortField(String sortBy) {
        switch (sortBy) {
            case "volumeRatio": return "\"量比\"";
            case "changePercent": return "\"涨跌幅\"";
            case "turnover": return "\"换手率\"";
            case "amplitude": return "\"振幅\"";
            default: return null;
        }
    }

    private String formatDate(String d) {
        if (d == null) return null;
        if (d.length() == 10 && d.charAt(4) == '-') {
            return d;
        }
        if (d.length() == 8) {
            return d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6, 8);
        }
        return d;
    }
}