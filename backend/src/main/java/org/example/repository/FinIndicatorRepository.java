package org.example.repository;

import org.example.model.FinIndicator;
import org.example.model.FinIndicatorId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface FinIndicatorRepository extends JpaRepository<FinIndicator, FinIndicatorId> {

    // 使用派生查询获取最新一期财报（更简洁，无需 @Query）
    FinIndicator findFirstByCodeOrderByEndDateDesc(String code);

    // 获取某只股票最近 N 期财报（使用 Pageable 返回 List）
    @Query("SELECT f FROM FinIndicator f WHERE f.code = :code ORDER BY f.endDate DESC")
    List<FinIndicator> findRecentByCode(@Param("code") String code, Pageable pageable);

    // 根据 ROE 筛选最新一期财务数据（ROE > 指定值）
    @Query("SELECT f FROM FinIndicator f WHERE f.roe > :roe AND f.endDate = (SELECT MAX(f2.endDate) FROM FinIndicator f2 WHERE f2.code = f.code) ORDER BY f.roe DESC")
    List<FinIndicator> findTopByRoe(@Param("roe") double roe, Pageable pageable);

    /**
     * 🆕 批量查询每只股票的最新一期财报
     *
     * 用 PostgreSQL 的 DISTINCT ON 取每个 code 的最新 end_date：
     *   SELECT DISTINCT ON (f."代码") f.*
     *   FROM fin_indicator f
     *   WHERE f."代码" IN (:codes)
     *   ORDER BY f."代码", f.end_date DESC
     *
     * ⚠️ 注意：
     *   - 表名 fin_indicator、列名 "代码"、end_date 需和你数据库一致
     *   - IN (:codes) 在 codes 很大（> 1000）时建议分批调用
     *
     * @param codes 股票代码列表
     * @return 每只股票的最新一期财报，可能少于 codes.size()（有些股票没有财报）
     */
    @Query(value = "SELECT DISTINCT ON (f.\"代码\") f.* FROM fin_indicator f " +
            "WHERE f.\"代码\" IN (:codes) " +
            "ORDER BY f.\"代码\", f.end_date DESC", nativeQuery = true)
    List<FinIndicator> findLatestByCodes(@Param("codes") List<String> codes);
}