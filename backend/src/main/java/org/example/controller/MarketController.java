package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.repository.StockRealtimeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Tag(name = "市场", description = "市场统计、涨跌分布、异动榜")
@RestController
@RequestMapping("/api/market")
public class MarketController {

    @Autowired
    private StockRealtimeRepository repository;

    @Operation(
            summary = "市场统计",
            description = "返回涨跌家数、涨跌停家数。缓存 60 秒。"
    )
    @GetMapping("/stats")
    @Cacheable(value = "marketStats", condition = "#refresh == false")
    public Map<String, Object> getMarketStats(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<Map<String, Object>> statsList = repository.getMarketStats();
        if (statsList == null || statsList.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("total", 0);
            empty.put("up", 0);
            empty.put("down", 0);
            empty.put("flat", 0);
            empty.put("limitUp", 0);
            empty.put("limitDown", 0);
            return empty;
        }
        return toLinkedHashMap(statsList.get(0));
    }

    @Operation(
            summary = "涨跌幅分布",
            description = "返回按 1% 分组的涨跌幅直方图。缓存 60 秒。"
    )
    @GetMapping("/histogram")
    @Cacheable(value = "marketHistogram", condition = "#refresh == false")
    public Map<String, Object> getHistogram(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<Double> changes = repository.getAllChangePercent();
        if (changes == null || changes.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("bins", Collections.emptyList());
            empty.put("total", 0);
            return empty;
        }
        Map<Integer, Long> grouped = changes.stream()
                .filter(Objects::nonNull)
                .map(v -> (int) Math.floor(v))
                .collect(Collectors.groupingBy(k -> k, Collectors.counting()));

        List<Map<String, Object>> bins = new ArrayList<>();
        grouped.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> {
                    Map<String, Object> bin = new LinkedHashMap<>();
                    bin.put("range", e.getKey() + "%~" + (e.getKey() + 1) + "%");
                    bin.put("count", e.getValue());
                    bins.add(bin);
                });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bins", bins);
        result.put("total", changes.size());
        return result;
    }

    @Operation(
            summary = "成交额集中度",
            description = "返回前 10% 股票成交额占比。缓存 60 秒。"
    )
    @GetMapping("/concentration")
    @Cacheable(value = "marketConcentration", condition = "#refresh == false")
    public Map<String, Double> getConcentration(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        Double concentration = repository.getVolumeConcentration();
        if (concentration == null) concentration = 0.0;
        Map<String, Double> result = new LinkedHashMap<>();
        result.put("concentration", concentration);
        return result;
    }

    @Operation(
            summary = "量比异动榜",
            description = "返回量比 > 3、涨幅 2-8% 的股票。缓存 60 秒。"
    )
    @GetMapping("/volume-spike")
    @Cacheable(value = "marketVolumeSpike", condition = "#refresh == false")
    public List<Map<String, Object>> getVolumeSpike(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<Object[]> rows = repository.findVolumeSpike();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("volumeRatio", row[4]);
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "振幅极端榜",
            description = "返回振幅 > 8% 的股票。缓存 60 秒。"
    )
    @GetMapping("/amplitude-extreme")
    @Cacheable(value = "marketAmplitudeExtreme", condition = "#refresh == false")
    public List<Map<String, Object>> getAmplitudeExtreme(
            @Parameter(description = "是否跳过缓存")
            @RequestParam(defaultValue = "false") boolean refresh) {
        List<Object[]> rows = repository.findAmplitudeExtreme();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("amplitude", row[4]);
            list.add(item);
        }
        return list;
    }

    @Operation(
            summary = "数据新鲜度",
            description = "返回数据最后更新时间、总条数、延迟分钟数。不缓存。"
    )
    @GetMapping("/freshness")
    public Map<String, Object> getFreshness() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> rows = repository.getFreshness();
            if (rows != null && !rows.isEmpty()) {
                Map<String, Object> row = toLinkedHashMap(rows.get(0));
                Object lastUpdate = row.get("last_update");
                Object totalCount = row.get("total_count");

                result.put("lastUpdate", lastUpdate != null ? lastUpdate.toString() : null);
                result.put("totalCount", totalCount != null ? totalCount : 0);

                if (lastUpdate != null) {
                    try {
                        String timeStr = lastUpdate.toString().replace(" ", "T");
                        if (timeStr.contains(".")) {
                            timeStr = timeStr.substring(0, timeStr.indexOf("."));
                        }
                        LocalDateTime last = LocalDateTime.parse(timeStr);
                        long lagMinutes = Duration.between(last, LocalDateTime.now()).toMinutes();
                        result.put("lagMinutes", Math.max(lagMinutes, 0));
                    } catch (Exception e) {
                        result.put("lagMinutes", null);
                    }
                } else {
                    result.put("lagMinutes", null);
                }
            } else {
                result.put("lastUpdate", null);
                result.put("totalCount", 0);
                result.put("lagMinutes", null);
            }
        } catch (Exception e) {
            result.put("lastUpdate", null);
            result.put("totalCount", 0);
            result.put("lagMinutes", null);
            result.put("error", e.getMessage());
        }
        return result;
    }

    private Map<String, Object> toLinkedHashMap(Map<String, Object> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (source == null) return result;
        for (Map.Entry<String, Object> e : source.entrySet()) {
            result.put(e.getKey(), e.getValue());
        }
        return result;
    }
}