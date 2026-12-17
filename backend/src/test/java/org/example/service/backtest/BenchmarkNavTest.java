package org.example.service.backtest;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 基准净值计算测试
 *
 * 直接调 MultiBacktestEngine.calcNav（包级可见的 static 方法），
 * 不再抄生产代码，保证测试和实现一致。
 */
class BenchmarkNavTest {

    /**
     * 计算净值：价格从 100 涨到 120，净值应为 1.0 → 1.2
     */
    @Test
    void testCalcNavSimple() {
        List<String> dates = Arrays.asList("2026-01-01", "2026-01-02", "2026-01-03");
        Map<String, Double> closeMap = new HashMap<>();
        closeMap.put("2026-01-01", 100.0);
        closeMap.put("2026-01-02", 110.0);
        closeMap.put("2026-01-03", 120.0);

        // 🆕 直接调生产代码
        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertEquals(3, nav.size());
        assertEquals(1.0, nav.get(0), 0.001);
        assertEquals(1.1, nav.get(1), 0.001);
        assertEquals(1.2, nav.get(2), 0.001);
    }

    /**
     * 日期缺失：用前一天的净值顶替
     */
    @Test
    void testCalcNavMissingDate() {
        List<String> dates = Arrays.asList("2026-01-01", "2026-01-02", "2026-01-03");
        Map<String, Double> closeMap = new HashMap<>();
        closeMap.put("2026-01-01", 100.0);
        // 2026-01-02 缺失
        closeMap.put("2026-01-03", 120.0);

        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertEquals(3, nav.size());
        assertEquals(1.0, nav.get(0), 0.001);
        assertEquals(1.0, nav.get(1), 0.001);  // 缺失 → 用前一天
        assertEquals(1.2, nav.get(2), 0.001);
    }

    /**
     * 空 closeMap：返回全 1.0
     */
    @Test
    void testCalcNavEmpty() {
        List<String> dates = Arrays.asList("2026-01-01", "2026-01-02");
        Map<String, Double> closeMap = new HashMap<>();

        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertEquals(2, nav.size());
        assertEquals(1.0, nav.get(0), 0.001);
        assertEquals(1.0, nav.get(1), 0.001);
    }

    /**
     * 🆕 验证首日就缺失的情况：
     * 第一天缺失 → 用 1.0 占位；第二天有值 → base 从第二天开始
     */
    @Test
    void testCalcNavFirstDayMissing() {
        List<String> dates = Arrays.asList("2026-01-01", "2026-01-02", "2026-01-03");
        Map<String, Double> closeMap = new HashMap<>();
        // 2026-01-01 缺失
        closeMap.put("2026-01-02", 100.0);
        closeMap.put("2026-01-03", 120.0);

        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertEquals(3, nav.size());
        assertEquals(1.0, nav.get(0), 0.001);  // 首日缺失 → 1.0 占位
        assertEquals(1.0, nav.get(1), 0.001);  // base = 100，100/100 = 1.0
        assertEquals(1.2, nav.get(2), 0.001);  // 120/100 = 1.2
    }

    /**
     * 🆕 验证空日期列表
     */
    @Test
    void testCalcNavEmptyDates() {
        List<String> dates = Collections.emptyList();
        Map<String, Double> closeMap = new HashMap<>();
        closeMap.put("2026-01-01", 100.0);

        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertTrue(nav.isEmpty());
    }

    /**
     * 🆕 验证含 null 收盘价（safeDouble 之后是 0）：
     * 生产代码里 closeMap 已经经过 safeDouble，null 会变成 0.0
     * 所以这里传 0.0 模拟，base 仍然是第一个非 null 值
     */
    @Test
    void testCalcNavWithZeroClose() {
        List<String> dates = Arrays.asList("2026-01-01", "2026-01-02", "2026-01-03");
        Map<String, Double> closeMap = new HashMap<>();
        closeMap.put("2026-01-01", 100.0);
        closeMap.put("2026-01-02", 0.0);   // safeDouble(null) = 0
        closeMap.put("2026-01-03", 120.0);

        List<Double> nav = MultiBacktestEngine.calcNav(dates, closeMap);

        assertEquals(3, nav.size());
        assertEquals(1.0, nav.get(0), 0.001);
        assertEquals(0.0, nav.get(1), 0.001);  // 0 / 100 = 0
        assertEquals(1.2, nav.get(2), 0.001);
    }
}