package org.example.repository;

import org.example.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);

    // ===== 🆕 管理后台 =====

    /**
     * 按手机号或昵称搜索
     */
    @Query("SELECT u FROM User u WHERE u.phone LIKE %:keyword% OR u.nickname LIKE %:keyword%")
    Page<User> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    /**
     * 统计指定时间之后创建的用户
     */
    long countByCreatedAtAfter(LocalDateTime time);

    /**
     * 按状态统计
     */
    long countByStatus(String status);
}