package org.example.repository;

import org.example.model.DailyBasic;
import org.example.model.DailyBasicId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyBasicRepository extends JpaRepository<DailyBasic, DailyBasicId> {

    /**
     * 查某只股票最新一期 PE/PB
     */
    @Query("SELECT d FROM DailyBasic d WHERE d.code = :code ORDER BY d.date DESC LIMIT 1")
    DailyBasic findLatestByCode(@Param("code") String code);
}