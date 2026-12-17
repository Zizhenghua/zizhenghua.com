package org.example.repository;

import org.example.model.StkLimit;
import org.example.model.StkLimitId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StkLimitRepository extends JpaRepository<StkLimit, StkLimitId> {

    List<StkLimit> findByCodeAndTradeDateBetweenOrderByTradeDateAsc(
            String code, String startDate, String endDate);
}
