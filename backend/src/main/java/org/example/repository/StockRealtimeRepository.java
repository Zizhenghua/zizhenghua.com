package org.example.repository;

import org.example.model.StockRealtime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Map;

public interface StockRealtimeRepository extends JpaRepository<StockRealtime, String> {

    // ===== 原有方法（保留，兼容旧调用）=====
    @Query(value = "SELECT * FROM realtime WHERE \"涨跌幅\" IS NOT NULL ORDER BY \"涨跌幅\" DESC LIMIT 20", nativeQuery = true)
    List<StockRealtime> findTop20ByOrderByChangePercentDesc();

    @Query(value = "SELECT * FROM realtime WHERE \"涨跌幅\" IS NOT NULL ORDER BY \"涨跌幅\" ASC LIMIT 20", nativeQuery = true)
    List<StockRealtime> findTop20ByOrderByChangePercentAsc();

    // ===== 🆕 排除指数版本 =====
    @Query(value = "SELECT * FROM realtime WHERE \"涨跌幅\" IS NOT NULL AND \"名称\" NOT LIKE '%指数%' ORDER BY \"涨跌幅\" DESC LIMIT 20", nativeQuery = true)
    List<StockRealtime> findTop20ByOrderByChangePercentDescExcludeIndex();

    @Query(value = "SELECT * FROM realtime WHERE \"涨跌幅\" IS NOT NULL AND \"名称\" NOT LIKE '%指数%' ORDER BY \"涨跌幅\" ASC LIMIT 20", nativeQuery = true)
    List<StockRealtime> findTop20ByOrderByChangePercentAscExcludeIndex();

    @Query(value = "SELECT \"代码\", \"名称\", \"最新价\", \"涨跌幅\", \"换手率\" FROM realtime WHERE \"名称\" NOT LIKE '%指数%' ORDER BY \"换手率\" DESC LIMIT 20", nativeQuery = true)
    List<Object[]> findTop20ByTurnoverExcludeIndex();

    // ===== 其他方法不变 =====
    @Query(value = "SELECT " +
            "COUNT(*) AS total, " +
            "SUM(CASE WHEN \"涨跌幅\" > 0 THEN 1 ELSE 0 END) AS up, " +
            "SUM(CASE WHEN \"涨跌幅\" < 0 THEN 1 ELSE 0 END) AS down, " +
            "SUM(CASE WHEN \"涨跌幅\" = 0 THEN 1 ELSE 0 END) AS flat, " +
            "SUM(CASE WHEN \"涨跌幅\" >= 9.9 THEN 1 ELSE 0 END) AS limit_up, " +
            "SUM(CASE WHEN \"涨跌幅\" <= -9.9 THEN 1 ELSE 0 END) AS limit_down " +
            "FROM realtime WHERE \"涨跌幅\" IS NOT NULL", nativeQuery = true)
    List<Map<String, Object>> getMarketStats();

    @Query(value = "SELECT " +
            "MAX(update_time) AS last_update, " +
            "COUNT(*) AS total_count " +
            "FROM realtime", nativeQuery = true)
    List<Map<String, Object>> getFreshness();

    @Query(value = "SELECT \"涨跌幅\" FROM realtime WHERE \"涨跌幅\" IS NOT NULL", nativeQuery = true)
    List<Double> getAllChangePercent();

    @Query(value = "WITH ranked AS (" +
            "SELECT \"成交额\", PERCENT_RANK() OVER (ORDER BY \"成交额\" DESC) AS pct_rank " +
            "FROM realtime WHERE \"成交额\" > 0) " +
            "SELECT SUM(CASE WHEN pct_rank <= 0.1 THEN \"成交额\" ELSE 0 END) / SUM(\"成交额\") " +
            "FROM ranked", nativeQuery = true)
    Double getVolumeConcentration();

    @Query(value = "SELECT \"代码\", \"名称\", \"最新价\", \"涨跌幅\", \"量比\" FROM realtime " +
            "WHERE \"量比\" > 3 AND \"涨跌幅\" BETWEEN 2 AND 8 AND \"名称\" NOT LIKE '%指数%' " +
            "ORDER BY \"量比\" DESC LIMIT 20", nativeQuery = true)
    List<Object[]> findVolumeSpike();

    @Query(value = "SELECT \"代码\", \"名称\", \"最新价\", \"涨跌幅\", \"振幅\" FROM realtime " +
            "WHERE \"振幅\" > 8 AND \"名称\" NOT LIKE '%指数%' " +
            "ORDER BY \"振幅\" DESC LIMIT 20", nativeQuery = true)
    List<Object[]> findAmplitudeExtreme();

    @Query(value = "SELECT \"代码\", \"名称\", \"最新价\", \"涨跌幅\", \"换手率\" FROM realtime " +
            "WHERE \"名称\" NOT LIKE '%指数%' ORDER BY \"换手率\" DESC LIMIT 20", nativeQuery = true)
    List<Object[]> findTop20ByTurnover();
}