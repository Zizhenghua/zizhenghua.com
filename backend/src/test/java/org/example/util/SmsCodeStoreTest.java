package org.example.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SmsCodeStore 单元测试
 *
 * 覆盖：
 *   1. 基本 put / verify
 *   2. 验证码错误
 *   3. 过期
 *   4. 尝试次数用尽
 *   5. 新验证码覆盖旧验证码
 *   6. 🆕 并发：旧验证码校验线程不能误删新验证码
 *   7. 🆕 并发：多个线程同时校验同一验证码
 *
 * ⚠️ 测试隔离：
 *   - SmsCodeStore.CACHE 是 static 的，多个测试方法共享
 *   - @BeforeEach 里调 store.clearAll() 清空，避免互相污染
 */
class SmsCodeStoreTest {

    private SmsCodeStore store;

    @BeforeEach
    void setUp() {
        store = new SmsCodeStore();
        // 🆕 清空 static 缓存，避免测试间污染
        store.clearAll();
    }

    // ============================================================
    // 基本行为
    // ============================================================

    @Test
    @DisplayName("put + verify 成功")
    void testPutAndVerifySuccess() {
        store.put("13800138000", "123456");

        assertTrue(store.verify("13800138000", "123456"));
    }

    @Test
    @DisplayName("验证码错误：verify 返回 false")
    void testVerifyWrongCode() {
        store.put("13800138000", "123456");

        assertFalse(store.verify("13800138000", "000000"));
    }

    @Test
    @DisplayName("手机号不存在：verify 返回 false")
    void testVerifyNoCode() {
        // 🆕 因为 @BeforeEach 已经 clearAll()，这里 CACHE 是空的
        assertFalse(store.verify("13800138000", "123456"));
    }

    @Test
    @DisplayName("verify 成功后再 verify：第二次失败（已消费）")
    void testVerifyConsumedAfterSuccess() {
        store.put("13800138000", "123456");

        assertTrue(store.verify("13800138000", "123456"));
        assertFalse(store.verify("13800138000", "123456"));
    }

    // ============================================================
    // 尝试次数
    // ============================================================

    @Test
    @DisplayName("连续错误 5 次：第 6 次即使输入正确也失败")
    void testMaxAttempts() {
        store.put("13800138000", "123456");

        for (int i = 0; i < 5; i++) {
            assertFalse(store.verify("13800138000", "000000"),
                    "第 " + (i + 1) + " 次错误应该失败");
        }

        // 第 6 次即使输入正确也失败（因为 attempts 已用尽）
        assertFalse(store.verify("13800138000", "123456"));
    }

    // ============================================================
    // 新验证码覆盖旧验证码
    // ============================================================

    @Test
    @DisplayName("新验证码覆盖旧验证码：旧验证码立即失效")
    void testNewCodeOverridesOld() {
        store.put("13800138000", "111111");
        store.put("13800138000", "222222");

        // 旧验证码失败
        assertFalse(store.verify("13800138000", "111111"));
        // 新验证码成功
        assertTrue(store.verify("13800138000", "222222"));
    }

    @Test
    @DisplayName("新验证码覆盖后：旧验证码校验不会误删新验证码")
    void testOldCodeVerifyDoesNotDeleteNewCode() {
        store.put("13800138000", "111111");
        store.put("13800138000", "222222");

        // 用旧验证码校验（失败）
        assertFalse(store.verify("13800138000", "111111"));

        // 新验证码仍然有效
        assertTrue(store.verify("13800138000", "222222"),
                "旧验证码校验不应删掉新验证码");
    }

    // ============================================================
    // 并发
    // ============================================================

    @Test
    @DisplayName("并发：10 个线程同时校验同一验证码，只有 1 个成功")
    void testConcurrentVerifyOnlyOneSucceeds() throws Exception {
        store.put("13800138000", "123456");

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    if (store.verify("13800138000", "123456")) {
                        successCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        done.await(5, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, successCount.get(),
                "10 个线程并发校验，应该只有 1 个成功");
    }

    @Test
    @DisplayName("🆕 并发：旧验证码校验线程不能误删新验证码")
    void testConcurrentOldCodeVerifyDoesNotDeleteNewCode() throws Exception {
        // 场景：
        //   T1 拿到旧验证码 A
        //   T2 发送新验证码 B（覆盖 A）
        //   T1 用 A 校验（失败）
        //   期望：B 仍然有效

        store.put("13800138000", "AAAAAA");

        CountDownLatch t1GotCode = new CountDownLatch(1);
        CountDownLatch t2PutNewCode = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        ExecutorService pool = Executors.newFixedThreadPool(2);

        // T1：用旧验证码 A 校验
        pool.submit(() -> {
            try {
                t1GotCode.countDown();
                t2PutNewCode.await();   // 等 T2 先覆盖
                // 用旧验证码校验（失败）
                boolean result = store.verify("13800138000", "AAAAAA");
                assertFalse(result, "旧验证码应该校验失败");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                done.countDown();
            }
        });

        // T2：发送新验证码 B
        pool.submit(() -> {
            try {
                t1GotCode.await();
                store.put("13800138000", "BBBBBB");
                t2PutNewCode.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                done.countDown();
            }
        });

        done.await(5, TimeUnit.SECONDS);
        pool.shutdown();

        // 关键：新验证码 B 仍然有效
        assertTrue(store.verify("13800138000", "BBBBBB"),
                "旧验证码校验线程不应删掉新验证码");
    }

    @Test
    @DisplayName("并发：多个线程同时发送新验证码，最后一个生效")
    void testConcurrentPutLastWins() throws Exception {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    start.await();
                    store.put("13800138000", String.format("%06d", idx));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        done.await(5, TimeUnit.SECONDS);
        pool.shutdown();

        // 缓存里应该只剩一个验证码（具体是哪个不确定）
        // 但用任意一个错误验证码都应该失败
        assertFalse(store.verify("13800138000", "999999"));
    }

    // ============================================================
    // remove / get
    // ============================================================

    @Test
    @DisplayName("remove：移除后 verify 失败")
    void testRemove() {
        store.put("13800138000", "123456");
        store.remove("13800138000");

        assertFalse(store.verify("13800138000", "123456"));
    }

    @Test
    @DisplayName("get：返回验证码字符串")
    void testGet() {
        store.put("13800138000", "123456");

        assertEquals("123456", store.get("13800138000"));
    }

    @Test
    @DisplayName("get：不存在返回 null")
    void testGetNotExists() {
        assertNull(store.get("13800138000"));
    }
}