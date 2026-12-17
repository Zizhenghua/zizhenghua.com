package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * API Key
 *
 * 用户注册后自动生成一个默认 Key。
 * 用户可以在「账号设置」页面查看、重置、删除。
 */
@Entity
@Table(name = "api_keys")
@Data
public class ApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /**
     * API Key（64 位随机字符串）
     */
    @Column(name = "api_key", nullable = false, unique = true, length = 64)
    private String apiKey;

    /**
     * Key 名称（用户自定义，方便区分）
     */
    @Column(name = "name", length = 100)
    private String name;

    /**
     * 每日调用上限
     */
    @Column(name = "daily_limit")
    private Integer dailyLimit = 1000;

    /**
     * 每月调用上限
     */
    @Column(name = "monthly_limit")
    private Integer monthlyLimit = 10000;

    /**
     * 是否启用
     */
    @Column(name = "enabled", nullable = false)
    private Boolean enabled = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /**
     * 过期时间：null 表示永不过期
     */
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    /**
     * 最后使用时间
     */
    @Column(name = "last_used_at")
    private LocalDateTime lastUsedAt;
}