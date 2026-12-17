package org.example.repository;

import org.example.model.SwIndexDaily;
import org.example.model.SwIndexDailyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface SwIndexDailyRepository extends JpaRepository<SwIndexDaily, SwIndexDailyId> {

    // ---- 已有 ----
    @Query("SELECT MAX(s.date) FROM SwIndexDaily s WHERE s.code LIKE '801%'")
    String findLatestDate();

    @Query("SELECT s FROM SwIndexDaily s WHERE s.code LIKE '801%' AND s.date = :date ORDER BY s.code ASC")
    List<SwIndexDaily> findByDate(@Param("date") String date);

    @Query("SELECT s FROM SwIndexDaily s WHERE s.code LIKE '801%' AND s.date = :date ORDER BY s.changePercent DESC")
    List<SwIndexDaily> findByDateOrderByChangePercentDesc(@Param("date") String date);

    // ---- 新增：行业成交额排行（原生 SQL） ----
    @Query(value = "SELECT \"名称\", \"成交额\", \"涨跌幅\" FROM sw_index_daily " +
            "WHERE \"代码\" LIKE '801%' AND \"日期\" = :date ORDER BY \"成交额\" DESC", nativeQuery = true)
    List<Object[]> findSectorAmountRanking(@Param("date") String date);
}