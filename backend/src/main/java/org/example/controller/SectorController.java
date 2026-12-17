package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.model.SwIndexDaily;
import org.example.repository.SwIndexDailyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@Tag(name = "行业", description = "申万行业指数")
@RestController
@RequestMapping("/api/sector")
public class SectorController {

    @Autowired
    private SwIndexDailyRepository repository;

    @Operation(
            summary = "行业涨跌幅",
            description = """
                    返回申万一级行业最新涨跌幅，按涨跌幅降序。
                    
                    **注意单位**：`amount` 单位是元。
                    """
    )
    @GetMapping("/performance")
    @Cacheable(value = "sectorPerformance", condition = "#refresh == false")
    public List<Map<String, Object>> getSectorPerformance(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        String latestDate = repository.findLatestDate();
        if (latestDate == null) return Collections.emptyList();
        List<SwIndexDaily> sectors = repository.findByDateOrderByChangePercentDesc(latestDate);
        List<Map<String, Object>> list = new ArrayList<>();
        for (SwIndexDaily s : sectors) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", s.getName());
            item.put("changePercent", s.getChangePercent());
            item.put("amount", s.getAmount());
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "行业成交额排行",
            description = "返回申万一级行业成交额排行。"
    )
    @GetMapping("/amount-ranking")
    @Cacheable(value = "sectorAmountRanking", condition = "#refresh == false")
    public List<Map<String, Object>> getSectorAmountRanking(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        String latestDate = repository.findLatestDate();
        if (latestDate == null) return Collections.emptyList();
        List<Object[]> rows = repository.findSectorAmountRanking(latestDate);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", row[0]);
            item.put("amount", row[1]);
            item.put("changePercent", row[2]);
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "行业数据日期",
            description = "返回行业数据最新日期。不缓存。"
    )
    @GetMapping("/freshness")
    public Map<String, Object> getFreshness() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("lastUpdate", repository.findLatestDate());
        return result;
    }
}
