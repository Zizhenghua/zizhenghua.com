package org.example.util;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 验证码缓存（Spring Bean）
 * - SmsController 写入
 * - AuthController 校验
 * - 定时清理过期验证码
 *
 * ⚠️ 单机缓存：多实例部署时验证码不共享
 *    - 如果后端多副本，需要改用 Redis
 *
 * 🆕 改动（修复竞态）：
 *   1. put 覆盖语义：同一手机号重新发送验证码时，新验证码覆盖旧验证码
 *      —— 旧验证码立即失效，不会再有"新旧验证码同时有效"的窗口
 *   2. verify 双重检查：在 synchronized 块内重新 CACHE.get(phone)
 *      —— 如果当前缓存里的对象不是自己拿到的那个（已被新验证码替换），
 *         直接返回 false，且不删任何东西
 *      —— 修复了"旧验证码校验线程误删新验证码"的 bug
 *   3. remove 用 CACHE.remove(phone, sc) 带 value 的版本
 *      —— 只有当前 value 还是 sc 时才删除，天然避免误删
 *
 * 行为约定：
 *   场景                                     期望行为
 *   ──────────────────────────────────────── ──────────────────────
 *   先发 A，再发 B                           A 立即失效，只有 B 有效
 *   用 A 校验，A 已被 B 覆盖                 校验失败，且不删 B
 *   用 B 校验，B 正确                        校验成功，B 被消费
 *   用 B 校验，B 错误，连续错 5 次            B 被移除，需重新发送
 *   用 A 校验，A 已过期                      校验失败，不影响 B
 */
@Component
public class SmsCodeStore {

    private static final Map<String, SmsCode> CACHE = new ConcurrentHashMap<>();

    /** 单个验证码最多尝试次数 */
    private static final int MAX_ATTEMPTS = 5;

    /** 验证码有效期（分钟） */
    private static final int EXPIRE_MINUTES = 5;

    /**
     * 写入验证码
     *
     * 🆕 覆盖语义：
     *   - 同一手机号再次调用 put，会直接替换旧的 SmsCode 对象
     *   - 旧对象被替换后，它的校验线程会在 synchronized 块内发现
     *     "CACHE.get(phone) != 自己"，从而直接返回 false
     *   - 所以旧验证码立即失效，不存在"新旧同时有效"的窗口
     *
     * @param phone 手机号
     * @param code  验证码
     */
    public void put(String phone, String code) {
        if (phone == null || code == null) return;
        CACHE.put(phone, new SmsCode(code, LocalDateTime.now().plusMinutes(EXPIRE_MINUTES)));
    }

    /**
     * 校验验证码（带重试次数限制）
     *
     * ⚠️ 并发安全：
     *   - synchronized (sc) 保证 attempts 检查和自增是原子的
     *   - 块内重新 CACHE.get(phone)，确认当前对象还是自己拿到的那个
     *     —— 如果已被新验证码替换，直接返回 false，不删任何东西
     *   - CACHE.remove(phone, sc) 带 value 的版本，只有 value 匹配才删除
     *
     * @return true = 验证成功（已自动移除）；false = 失败
     */
    public boolean verify(String phone, String inputCode) {
        if (phone == null || inputCode == null) return false;

        SmsCode sc = CACHE.get(phone);
        if (sc == null) return false;

        // 已过期：只在当前对象还是 sc 时才删（避免误删新验证码）
        if (sc.expireAt.isBefore(LocalDateTime.now())) {
            CACHE.remove(phone, sc);
            return false;
        }

        boolean success = false;

        // 对 SmsCode 对象加锁，保证 attempts 检查和自增是原子的
        synchronized (sc) {
            // 🆕 双重检查：缓存里的对象是否还是自己拿到的那个
            // 如果已被新验证码替换，本次校验直接失败，且不删任何东西
            SmsCode current = CACHE.get(phone);
            if (current != sc) {
                return false;
            }

            // 尝试次数用尽：移除
            if (sc.attempts.get() >= MAX_ATTEMPTS) {
                CACHE.remove(phone, sc);
                return false;
            }

            // 自增尝试次数
            sc.attempts.incrementAndGet();

            // 校验
            if (sc.code.equals(inputCode)) {
                success = true;
                CACHE.remove(phone, sc);
            }
        }

        return success;
    }

    /**
     * 读取验证码（返回 null 表示不存在或已过期）
     * —— 兼容旧调用
     */
    public String get(String phone) {
        if (phone == null) return null;
        SmsCode sc = CACHE.get(phone);
        if (sc == null) return null;
        if (sc.expireAt.isBefore(LocalDateTime.now())) {
            CACHE.remove(phone, sc);
            return null;
        }
        return sc.code;
    }

    /**
     * 移除验证码
     */
    public void remove(String phone) {
        if (phone == null) return;
        CACHE.remove(phone);
    }

    /**
     * 🆕 清空所有验证码（仅供测试使用）
     *
     * 为什么需要：
     *   - CACHE 是 static 的，多个测试方法共享
     *   - 测试之间需要隔离，否则会互相污染
     *     （例如 testPutAndVerifySuccess 放的验证码，
     *      会被 testVerifyNoCode 看到，导致断言失败）
     *   - 包级可见，测试类在同一个包 org.example.util 下能访问
     */
    void clearAll() {
        CACHE.clear();
    }

    /**
     * 定时清理过期验证码（每 5 分钟）
     */
    @Scheduled(fixedRate = 300_000)
    public void cleanup() {
        LocalDateTime now = LocalDateTime.now();
        CACHE.entrySet().removeIf(e -> e.getValue().expireAt.isBefore(now));
    }

    private static class SmsCode {
        final String code;
        final LocalDateTime expireAt;
        final AtomicInteger attempts = new AtomicInteger(0);

        SmsCode(String code, LocalDateTime expireAt) {
            this.code = code;
            this.expireAt = expireAt;
        }
    }
}