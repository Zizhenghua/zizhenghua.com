package org.example.repository;

import org.example.model.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    /**
     * 按 API Key 查找
     */
    Optional<ApiKey> findByApiKey(String apiKey);

    /**
     * 按用户 ID 查找所有 Key
     */
    List<ApiKey> findByUserIdOrderByCreatedAtDesc(Long userId);

    /**
     * 按用户 ID 和启用状态查找
     */
    List<ApiKey> findByUserIdAndEnabledOrderByCreatedAtDesc(Long userId, Boolean enabled);

    /**
     * 统计用户的 Key 数量
     */
    long countByUserId(Long userId);

    /**
     * 删除用户的所有 Key
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM ApiKey a WHERE a.userId = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    /**
     * 更新最后使用时间
     */
    @Modifying
    @Transactional
    @Query("UPDATE ApiKey a SET a.lastUsedAt = CURRENT_TIMESTAMP WHERE a.apiKey = :apiKey")
    void updateLastUsedAt(@Param("apiKey") String apiKey);
}