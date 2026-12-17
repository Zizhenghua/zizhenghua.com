package org.example.repository;

import org.example.model.AdjFactor;
import org.example.model.AdjFactorId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdjFactorRepository extends JpaRepository<AdjFactor, AdjFactorId> {

    List<AdjFactor> findByCodeAndTradeDateBetweenOrderByTradeDateAsc(
            String code, String startDate, String endDate);
}
