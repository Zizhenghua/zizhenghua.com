package org.example.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
@ToString(exclude = "password")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 20)
    private String phone;

    @Column(nullable = false)
    private String password;

    @Column(length = 50)
    private String nickname;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * Token 版本号：改密码/重置密码时 +1，旧 token 立即失效
     */
    @Column(name = "token_version", nullable = false)
    private Integer tokenVersion = 0;

    /**
     * 登录失败次数：连续失败 5 次锁定账号
     */
    @Column(name = "failed_login_attempts", nullable = false)
    private Integer failedLoginAttempts = 0;

    /**
     * 锁定截止时间：null 表示未锁定
     */
    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    /**
     * 🆕 角色：USER / ADMIN
     * - USER：普通用户
     * - ADMIN：管理员
     */
    @Column(name = "role", length = 20, nullable = false)
    private String role = "USER";

    /**
     * 🆕 状态：ACTIVE / DISABLED
     * - ACTIVE：正常
     * - DISABLED：被管理员禁用
     */
    @Column(name = "status", length = 20, nullable = false)
    private String status = "ACTIVE";

    /**
     * 🆕 最后登录时间
     */
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    /**
     * 是否是管理员
     */
    public boolean isAdmin() {
        return "ADMIN".equals(this.role);
    }

    /**
     * 是否被禁用
     */
    public boolean isDisabled() {
        return "DISABLED".equals(this.status);
    }
}