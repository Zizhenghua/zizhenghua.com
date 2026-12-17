package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.model.StockBasic;
import org.example.repository.StockBasicRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "基础信息", description = "股票代码、名称、交易所、市场基础信息")
@RestController
@RequestMapping("/api/stock-basic")
public class StockBasicController {

    /** 🆕 单次返回行数上限 */
    private static final int MAX_LINES = 6000;

    @Autowired
    private StockBasicRepository repository;

    /**
     * 🆕 加 limit 参数
     *   - 默认 6000（覆盖全市场）
     *   - 最大 6000
     */
    @Operation(
            summary = "股票基础信息列表",
            description = "数据源：stock_basic。按股票代码排序；limit 默认和最大均为 6000。"
    )
    @GetMapping("/list")
    public List<StockBasic> listAll(
            @RequestParam(defaultValue = "6000") int limit) {
        if (limit > MAX_LINES) limit = MAX_LINES;
        if (limit < 1) limit = 6000;

        List<StockBasic> all = repository.findAllOrderByCode();
        if (all.size() > limit) {
            return all.subList(0, limit);
        }
        return all;
    }

    @Operation(
            summary = "搜索股票基础信息",
            description = "数据源：stock_basic。支持按代码或名称关键字搜索；page 从 1 开始，size 最大 6000；返回 data 和 totalCount。"
    )
    @GetMapping("/search")
    public Map<String, Object> searchStocks(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        // 🆕 size 上限 6000
        if (size > MAX_LINES) size = MAX_LINES;
        if (size < 1) size = 20;
        if (page < 1) page = 1;

        int offset = (page - 1) * size;
        List<StockBasic> list;
        long total;

        if (keyword == null || keyword.trim().isEmpty()) {
            list = repository.findAllOrderByCodeWithOffset(offset, size);
            total = repository.count();
        } else {
            list = repository.searchByKeyword(keyword, offset, size);
            total = repository.countByKeyword(keyword);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("data", list);
        result.put("totalCount", total);
        return result;
    }

    // 🆕 按代码查股票基础信息
    @Operation(
            summary = "按代码查询股票基础信息",
            description = "数据源：stock_basic。按股票代码查询代码、名称、交易所和市场；不存在时返回空对象。"
    )
    @GetMapping("/{code}")
    public Map<String, Object> getByCode(@PathVariable String code) {
        return repository.findById(code)
                .map(s -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("code", s.getCode());
                    m.put("name", s.getName());
                    m.put("exchange", s.getExchange());
                    m.put("market", s.getMarket());
                    return m;
                })
                .orElse(Collections.emptyMap());
    }
}
