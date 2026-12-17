package org.example.controller;

import org.example.model.SwIndexDaily;
import org.example.repository.SwIndexDailyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SectorControllerTest {

    @Mock private SwIndexDailyRepository repository;

    @InjectMocks private SectorController controller;

    private SwIndexDaily mockSector(String name, double changePercent, double amount) {
        SwIndexDaily s = new SwIndexDaily();
        s.setCode("801010");
        s.setDate("2026-09-13");
        s.setName(name);
        // 🆕 SwIndexDaily 的字段已改为 Double，不再用 BigDecimal.valueOf
        s.setChangePercent(changePercent);
        s.setAmount(amount);
        return s;
    }

    // ============================================================
    // /performance
    // ============================================================

    @Test
    @DisplayName("行业涨跌幅：正常返回")
    void testGetSectorPerformance() {
        when(repository.findLatestDate()).thenReturn("2026-09-13");
        when(repository.findByDateOrderByChangePercentDesc("2026-09-13"))
                .thenReturn(List.of(
                        mockSector("银行", 2.5, 100000),
                        mockSector("医药", -1.2, 80000)
                ));

        List<Map<String, Object>> result = controller.getSectorPerformance(false);

        assertEquals(2, result.size());
        assertEquals("银行", result.get(0).get("name"));
        // 🆕 changePercent 是 Double，直接比较
        assertEquals(2.5, ((Number) result.get(0).get("changePercent")).doubleValue(), 0.001);
        assertEquals(-1.2, ((Number) result.get(1).get("changePercent")).doubleValue(), 0.001);
    }

    @Test
    @DisplayName("行业涨跌幅：无数据返回空列表")
    void testGetSectorPerformanceNoData() {
        when(repository.findLatestDate()).thenReturn(null);

        List<Map<String, Object>> result = controller.getSectorPerformance(false);

        assertTrue(result.isEmpty());
    }

    // ============================================================
    // /amount-ranking
    // ============================================================

    @Test
    @DisplayName("行业成交额排行：正常返回")
    void testGetSectorAmountRanking() {
        when(repository.findLatestDate()).thenReturn("2026-09-13");
        when(repository.findSectorAmountRanking("2026-09-13"))
                .thenReturn(List.<Object[]>of(new Object[]{"银行", 100000, 2.5}));

        List<Map<String, Object>> result = controller.getSectorAmountRanking(false);

        assertEquals(1, result.size());
        assertEquals("银行", result.get(0).get("name"));
        assertEquals(100000, ((Number) result.get(0).get("amount")).doubleValue(), 0.001);
        assertEquals(2.5, ((Number) result.get(0).get("changePercent")).doubleValue(), 0.001);
    }

    @Test
    @DisplayName("行业成交额排行：无数据")
    void testGetSectorAmountRankingNoData() {
        when(repository.findLatestDate()).thenReturn(null);

        List<Map<String, Object>> result = controller.getSectorAmountRanking(false);

        assertTrue(result.isEmpty());
    }

    // ============================================================
    // /freshness
    // ============================================================

    @Test
    @DisplayName("数据日期：正常返回")
    void testGetFreshness() {
        when(repository.findLatestDate()).thenReturn("2026-09-13");

        Map<String, Object> result = controller.getFreshness();

        assertEquals("2026-09-13", result.get("lastUpdate"));
    }

    @Test
    @DisplayName("数据日期：无数据返回 null")
    void testGetFreshnessNull() {
        when(repository.findLatestDate()).thenReturn(null);

        Map<String, Object> result = controller.getFreshness();

        assertNull(result.get("lastUpdate"));
    }
}