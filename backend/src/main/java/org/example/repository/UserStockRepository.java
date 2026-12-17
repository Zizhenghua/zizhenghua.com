package org.example.repository;

import org.example.model.UserStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface UserStockRepository extends JpaRepository<UserStock, Long> {

    // 查询某个用户的所有自选股
    List<UserStock> findByUserId(Long userId);

    // 查询某个用户的某个自选股（用于检查是否已存在）
    Optional<UserStock> findByUserIdAndStockCode(Long userId, String stockCode);

    // 删除某个用户的某个自选股
    @Modifying
    @Transactional
    @Query("DELETE FROM UserStock u WHERE u.userId = :userId AND u.stockCode = :stockCode")
    void deleteByUserIdAndStockCode(@Param("userId") Long userId, @Param("stockCode") String stockCode);

    // 查询所有用户的自选股（用于定时任务批量推送）
    @Query("SELECT DISTINCT u.userId FROM UserStock u")
    List<Long> findAllUserIds();

    // 🆕 删除某个用户的所有自选股（管理后台删用户时用）
    @Modifying
    @Transactional
    @Query("DELETE FROM UserStock u WHERE u.userId = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}