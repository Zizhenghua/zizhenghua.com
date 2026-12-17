package org.example.repository;

import org.example.model.HistoryData;
import org.example.model.HistoryDataId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface HistoryDataRepository extends JpaRepository<HistoryData, HistoryDataId> {

    @Query(value = "SELECT * FROM history WHERE \"代码\" = :code AND date BETWEEN :startDate AND :endDate ORDER BY date ASC", nativeQuery = true)
    List<HistoryData> findByCodeAndDateRange(@Param("code") String code,
                                             @Param("startDate") String startDate,
                                             @Param("endDate") String endDate);

    @Query(value = "SELECT COUNT(*) > 0 FROM history WHERE \"代码\" = :code", nativeQuery = true)
    boolean existsByCode(@Param("code") String code);
}