package org.example.controller;

import org.example.repository.StockRealtimeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MarketControllerTest {

    @Mock private StockRealtimeRepository repository;

    @InjectMocks private MarketController controller;

    // ============================================================
    // /stats
    // ============================================================

    @Test
    @DisplayName("市场统计：正常返回")
    void testGetMarketStats() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("total", 5000);
        row.put("up", 2500);
        row.put("down", 2400);
        row.put("flat", 100);
        row.put("limit_up", 45);
        row.put("limit_down", 12);

        when(repository.getMarketStats()).thenReturn(List.of(row));

        Map<String, Object> result = controller.getMarketStats(false);

        assertEquals(5000, result.get("total"));
        assertEquals(2500, result.get("up"));
        assertEquals(2400, result.get("down"));
    }

    @Test
    @DisplayName("市场统计：空数据返回默认值")
    void testGetMarketStatsEmpty() {
        when(repository.getMarketStats()).thenReturn(Collections.emptyList());

        Map<String, Object> result = controller.getMarketStats(false);

        assertEquals(0, result.get("total"));
        assertEquals(0, result.get("up"));
        assertEquals(0, result.get("down"));
        assertEquals(0, result.get("flat"));
        assertEquals(0, result.get("limitUp"));
        assertEquals(0, result.get("limitDown"));
    }

    @Test
    @DisplayName("市场统计：null 返回默认值")
    void testGetMarketStatsNull() {
        when(repository.getMarketStats()).thenReturn(null);

        Map<String, Object> result = controller.getMarketStats(false);

        assertEquals(0, result.get("total"));
    }

    // ============================================================
    // /histogram
    // ============================================================

    @Test
    @DisplayName("直方图：正常返回")
    @SuppressWarnings("unchecked")
    void testGetHistogram() {
        when(repository.getAllChangePercent())
                .thenReturn(Arrays.asList(-1.5, 0.5, 0.7, 2.3, 2.8, 3.1));

        Map<String, Object> result = controller.getHistogram(false);

        assertNotNull(result.get("bins"));
        assertEquals(6, result.get("total"));
        List<Map<String, Object>> bins = (List<Map<String, Object>>) result.get("bins");
        assertFalse(bins.isEmpty());
    }

    @Test
    @DisplayName("直方图：空数据")
    void testGetHistogramEmpty() {
        when(repository.getAllChangePercent()).thenReturn(Collections.emptyList());

        Map<String, Object> result = controller.getHistogram(false);

        assertNotNull(result.get("bins"));
        assertTrue(((List<?>) result.get("bins")).isEmpty());
    }

    @Test
    @DisplayName("直方图：含 null 值不崩溃")
    void testGetHistogramWithNulls() {
        when(repository.getAllChangePercent())
                .thenReturn(Arrays.asList(1.0, null, 2.0, null));

        Map<String, Object> result = controller.getHistogram(false);

        assertNotNull(result.get("bins"));
        assertEquals(4, result.get("total"));
    }

    // ============================================================
    // /concentration
    // ============================================================

    @Test
    @DisplayName("集中度：正常返回")
    void testGetConcentration() {
        when(repository.getVolumeConcentration()).thenReturn(0.35);

        Map<String, Double> result = controller.getConcentration(false);

        assertEquals(0.35, result.get("concentration"), 0.001);
    }

    @Test
    @DisplayName("集中度：null 返回 0")
    void testGetConcentrationNull() {
        when(repository.getVolumeConcentration()).thenReturn(null);

        Map<String, Double> result = controller.getConcentration(false);

        assertEquals(0.0, result.get("concentration"), 0.001);
    }

    // ============================================================
    // /volume-spike
    // ============================================================

    @Test
    @DisplayName("量比异动榜：正常返回")
    void testGetVolumeSpike() {
        Object[] row = {"600519", "贵州茅台", 1800.0, 5.5, 4.2};
        // 🆕 显式指定泛型 List<Object[]>，避免 Mockito 泛型推断失败
        when(repository.findVolumeSpike()).thenReturn(List.<Object[]>of(row));

        List<Map<String, Object>> result = controller.getVolumeSpike(false);

        assertEquals(1, result.size());
        assertEquals("600519", result.get(0).get("code"));
        assertEquals("贵州茅台", result.get(0).get("name"));
    }

    // ============================================================
    // /amplitude-extreme
    // ============================================================

    @Test
    @DisplayName("振幅极端榜：正常返回")
    void testGetAmplitudeExtreme() {
        Object[] row = {"600519", "贵州茅台", 1800.0, 5.5, 12.3};
        // 🆕 显式指定泛型
        when(repository.findAmplitudeExtreme()).thenReturn(List.<Object[]>of(row));

        List<Map<String, Object>> result = controller.getAmplitudeExtreme(false);

        assertEquals(1, result.size());
        assertEquals("600519", result.get(0).get("code"));
        assertEquals(12.3, result.get(0).get("amplitude"));
    }

    // ============================================================
    // /freshness
    // ============================================================

    @Test
    @DisplayName("数据新鲜度：正常返回")
    void testGetFreshness() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("last_update", "2026-09-13 17:00:00");
        row.put("total_count", 5000);

        when(repository.getFreshness()).thenReturn(List.of(row));

        Map<String, Object> result = controller.getFreshness();

        assertEquals("2026-09-13 17:00:00", result.get("lastUpdate"));
        assertEquals(5000, result.get("totalCount"));
        assertNotNull(result.get("lagMinutes"));
    }

    @Test
    @DisplayName("数据新鲜度：空数据")
    void testGetFreshnessEmpty() {
        when(repository.getFreshness()).thenReturn(Collections.emptyList());

        Map<String, Object> result = controller.getFreshness();

        assertNull(result.get("lastUpdate"));
        assertEquals(0, result.get("totalCount"));
        assertNull(result.get("lagMinutes"));
    }

    @Test
    @DisplayName("数据新鲜度：last_update 为 null")
    void testGetFreshnessNullUpdate() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("last_update", null);
        row.put("total_count", 0);

        when(repository.getFreshness()).thenReturn(List.of(row));

        Map<String, Object> result = controller.getFreshness();

        assertNull(result.get("lastUpdate"));
        assertNull(result.get("lagMinutes"));
    }

    @Test
    @DisplayName("数据新鲜度：repository 抛异常，返回兜底")
    void testGetFreshnessException() {
        when(repository.getFreshness()).thenThrow(new RuntimeException("DB error"));

        Map<String, Object> result = controller.getFreshness();

        assertNull(result.get("lastUpdate"));
        assertEquals(0, result.get("totalCount"));
        assertEquals("DB error", result.get("error"));
    }
}