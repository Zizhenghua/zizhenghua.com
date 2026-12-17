package org.example.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 简单单机 IP 限流
 *
 * 🆕 改动：
 *   - 只对 /api/auth/* 限流（10 次/分钟）
 *   - 其他 /api/* 交给 ApiKeyAuthFilter 处理
 *   - 原因：ApiKeyAuthFilter 做了更细粒度的限流（请求次数 + 返回行数）
 *
 * 使用 Caffeine 缓存，自动清理不活跃的 IP，避免内存泄漏
 *
 * ⚠️ 多实例部署请改用 Nginx limit_req 或 Redis 限流
 *
 * 🆕 安全修复：
 *   - 默认不信任 X-Forwarded-For（防止伪造 IP 绕过限流）
 *   - 只有请求来自「可信代理」时，才解析 XFF
 *   - 可信代理通过 rate-limit.trusted-proxies 配置（逗号分隔）
 */
@Component
@Order(1)   // 先执行
public class RateLimitFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    /** auth 接口限流：10 次/分钟 */
    private static final int AUTH_LIMIT = 10;
    private static final long WINDOW_MS = 60_000L;

    /**
     * 🆕 可信代理 IP 列表（逗号分隔）
     * 默认空 → 不信任任何代理 → 直接用 request.getRemoteAddr()
     * 生产环境通过环境变量注入，如：rate-limit.trusted-proxies=10.0.0.1,10.0.0.2
     */
    @Value("${rate-limit.trusted-proxies:}")
    private String trustedProxiesConfig;

    private Set<String> trustedProxies = new HashSet<>();

    @jakarta.annotation.PostConstruct
    public void init() {
        if (trustedProxiesConfig != null && !trustedProxiesConfig.trim().isEmpty()) {
            Arrays.stream(trustedProxiesConfig.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(trustedProxies::add);
            log.info("[RateLimit] 可信代理已配置：{}", trustedProxies);
        } else {
            log.info("[RateLimit] 未配置可信代理，将不信任 X-Forwarded-For（安全默认）");
        }
    }

    private static class Counter {
        AtomicInteger count = new AtomicInteger(0);
        volatile long windowStart = System.currentTimeMillis();
    }

    /**
     * Caffeine 缓存：
     *   - expireAfterAccess(2 分钟)：2 分钟没访问的 IP 自动清除
     *   - maximumSize(100_000)：最多缓存 10 万个 IP，防止恶意大量 IP 打爆内存
     */
    private final Cache<String, Counter> cache = Caffeine.newBuilder()
            .expireAfterAccess(2, TimeUnit.MINUTES)
            .maximumSize(100_000)
            .build();

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String path = request.getRequestURI();

        // 🆕 只对 /api/auth/* 限流
        // 其他 /api/* 由 ApiKeyAuthFilter 处理（请求次数 + 返回行数）
        if (!path.startsWith("/api/auth/")) {
            chain.doFilter(req, res);
            return;
        }

        String ip = getClientIp(request);
        int limit = AUTH_LIMIT;

        Counter counter = cache.get(ip + "|" + limit, k -> new Counter());
        long now = System.currentTimeMillis();

        synchronized (counter) {
            if (now - counter.windowStart > WINDOW_MS) {
                counter.windowStart = now;
                counter.count.set(0);
            }
            if (counter.count.incrementAndGet() > limit) {
                response.setStatus(429);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write(
                        "{\"success\":false,\"message\":\"请求过于频繁，请稍后再试\",\"data\":null}"
                );
                return;
            }
        }

        chain.doFilter(req, res);
    }

    /**
     * 🆕 获取客户端真实 IP
     *
     * 安全策略：
     *   - 只有请求来自「可信代理」时，才解析 X-Forwarded-For
     *   - 否则直接用 request.getRemoteAddr()，防止伪造
     *
     * 注意：
     *   - trustedProxies 为空 → 永远不信任 XFF
     *   - XFF 取第一个非空的 IP（最接近客户端的）
     */
    private String getClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();

        // 不可信来源 → 直接用 remoteAddr，忽略 XFF
        if (trustedProxies.isEmpty() || !trustedProxies.contains(remoteAddr)) {
            return remoteAddr;
        }

        // 可信代理 → 解析 XFF
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            String[] parts = xff.split(",");
            // 取第一个非空 IP
            for (String part : parts) {
                String ip = part.trim();
                if (!ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                    return ip;
                }
            }
        }

        // XFF 无效 → 兜底用 remoteAddr
        return remoteAddr;
    }
}