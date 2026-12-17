package org.example.repository;

import org.example.model.BacktestHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface BacktestHistoryRepository extends JpaRepository<BacktestHistory, Long> {

    List<BacktestHistory> findByUserIdOrderByCreatedAtDesc(Long userId);

    /**
     * 🆕 分页版本
     */
    @Query("SELECT b FROM BacktestHistory b WHERE b.userId = :userId ORDER BY b.createdAt DESC")
    List<BacktestHistory> findByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId, Pageable pageable);

    long countByUserId(Long userId);

    // 🆕 删除某个用户的所有回测记录（管理后台删用户时用）
    @Modifying
    @Transactional
    @Query("DELETE FROM BacktestHistory b WHERE b.userId = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}