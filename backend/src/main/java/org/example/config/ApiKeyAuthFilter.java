package org.example.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.model.ApiKey;
import org.example.model.User;
import org.example.repository.UserRepository;
import org.example.service.ApiKeyService;
import org.example.service.ApiUsageService;
import org.example.util.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * API Key 校验 + JWT 校验 + 双维度限流（请求次数 + 返回行数）
 *
 * 🆕 改动：
 *   - /api/ai/*    跳过「双维度限流」，只做鉴权 + 打 authType
 *   - /api/agent/* 同上（Agent 工具接口自带「每日次数」限流）
 *   - 🆕 增加 X-Free-Skill: true 的免费通道（限额 30次/分钟，2万行/分钟）
 */
@Component
@Order(2)
public class ApiKeyAuthFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthFilter.class);

    // ===== 限流配置 =====
    private static final int ANON_REQ_LIMIT = 10;
    private static final long ANON_LINE_LIMIT = 10_000L;

    private static final int USER_REQ_LIMIT = 300;
    private static final long USER_LINE_LIMIT = 600_000L;

    // ===== 🆕 免费 Skill 通道限额 =====
    private static final int FREE_SKILL_REQ_LIMIT = 30;
    private static final long FREE_SKILL_LINE_LIMIT = 20_000L;

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_LINES_PER_REQUEST = 6000;

    /** 公开路径 */
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/auth/",
            "/api/stock-basic/",
            "/actuator/health"
    );

    /** 跳过双维度限流的路径（AI / Agent 接口自带「每日次数」限流） */
    private static final Set<String> SKIP_RATE_LIMIT_PATHS = Set.of(
            "/api/ai/",
            "/api/agent/"
    );

    public static final String ATTR_AUTH_TYPE = "authType";
    public static final String ATTR_CURRENT_USER = "currentUser";
    public static final String ATTR_API_KEY_USER_ID = "apiKeyUserId";
    public static final String ATTR_API_KEY_ID = "apiKeyId";
    public static final String ATTR_ESTIMATED_LINES = "estimatedLines";

    public static final String AUTH_TYPE_JWT = "jwt";
    public static final String AUTH_TYPE_API_KEY = "apiKey";
    public static final String AUTH_TYPE_ANONYMOUS = "anonymous";
    public static final String AUTH_TYPE_FREE_SKILL = "freeSkill"; // 🆕

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private ApiUsageService apiUsageService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserRepository userRepository;

    private final Cache<String, Counter> rateLimitCache = Caffeine.newBuilder()
            .expireAfterAccess(2, TimeUnit.MINUTES)
            .maximumSize(100_000)
            .build();

    private static class Counter {
        AtomicInteger requestCount = new AtomicInteger(0);
        AtomicLong lineCount = new AtomicLong(0);
        volatile long windowStart = System.currentTimeMillis();
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String path = request.getRequestURI();

        if (!path.startsWith("/api/")) {
            chain.doFilter(req, res);
            return;
        }

        boolean isPublic = isPublicPath(path);
        boolean skipRateLimit = isSkipRateLimitPath(path);

        String apiKey = extractApiKey(request);
        boolean isJwt = isJwtToken(request);
        int estimatedLines = skipRateLimit ? 0 : estimateLines(request, path);

        // ===== 🆕 0. 免费 Skill 通道（最高优先级） =====
        String isFreeSkill = request.getHeader("X-Free-Skill");
        if ("true".equalsIgnoreCase(isFreeSkill) && !isPublic) {
            String ip = getClientIp(request);

            LimitResult result = checkLimit(
                    "free_skill:" + ip, FREE_SKILL_REQ_LIMIT, FREE_SKILL_LINE_LIMIT, estimatedLines);
            if (!result.passed) {
                log.warn("[ApiKeyAuth] 免费 Skill 通道限流: ip={}", ip);
                writeLimitError(response, result);
                return;
            }

            request.setAttribute(ATTR_AUTH_TYPE, AUTH_TYPE_FREE_SKILL);
            request.setAttribute(ATTR_ESTIMATED_LINES, estimatedLines);
            chain.doFilter(req, res);
            return;
        }

        // ===== 1. JWT 用户 =====
        if (isJwt && !isPublic) {
            String ip = getClientIp(request);

            if (!skipRateLimit) {
                LimitResult result = checkLimit(
                        "jwt:" + ip, USER_REQ_LIMIT, USER_LINE_LIMIT, estimatedLines);
                if (!result.passed) {
                    writeLimitError(response, result);
                    return;
                }
            }

            AuthResult authResult = authenticateJwt(request);
            if (!authResult.passed) {
                writeError(response, 401, authResult.message);
                return;
            }

            request.setAttribute(ATTR_AUTH_TYPE, AUTH_TYPE_JWT);
            request.setAttribute(ATTR_CURRENT_USER, authResult.user);
            request.setAttribute(ATTR_ESTIMATED_LINES, estimatedLines);
            chain.doFilter(req, res);
            return;
        }

        // ===== 2. API Key 用户 =====
        if (apiKey != null) {
            Optional<ApiKey> keyOpt = apiKeyService.findByApiKey(apiKey);

            if (keyOpt.isEmpty()) {
                writeError(response, 401, "API Key 无效");
                return;
            }

            ApiKey key = keyOpt.get();

            if (!Boolean.TRUE.equals(key.getEnabled())) {
                writeError(response, 401, "API Key 已被禁用");
                return;
            }

            if (key.getExpiresAt() != null
                    && key.getExpiresAt().isBefore(java.time.LocalDateTime.now())) {
                writeError(response, 401, "API Key 已过期");
                return;
            }

            // AI / Agent 接口跳过 API Key 的「日/月配额」检查
            if (!skipRateLimit) {
                long todayUsage = apiUsageService.getTodayUsage(apiKey);
                if (todayUsage >= key.getDailyLimit()) {
                    writeError(response, 429, "今日配额已用完（" + todayUsage + "/" + key.getDailyLimit() + "）");
                    return;
                }

                long monthUsage = apiUsageService.getMonthUsage(apiKey);
                if (monthUsage >= key.getMonthlyLimit()) {
                    writeError(response, 429, "本月配额已用完（" + monthUsage + "/" + key.getMonthlyLimit() + "）");
                    return;
                }

                LimitResult result = checkLimit(
                        "key:" + apiKey, USER_REQ_LIMIT, USER_LINE_LIMIT, estimatedLines);
                if (!result.passed) {
                    writeLimitError(response, result);
                    return;
                }

                apiUsageService.increment(apiKey);
                try {
                    apiKeyService.updateLastUsedAt(apiKey);
                } catch (Exception e) {
                    log.warn("[ApiKeyAuth] 更新 lastUsedAt 失败: {}", e.getMessage());
                }
            }

            request.setAttribute(ATTR_AUTH_TYPE, AUTH_TYPE_API_KEY);
            request.setAttribute(ATTR_API_KEY_USER_ID, key.getUserId());
            request.setAttribute(ATTR_API_KEY_ID, key.getId());
            request.setAttribute(ATTR_ESTIMATED_LINES, estimatedLines);
            chain.doFilter(req, res);
            return;
        }

        // ===== 3. 匿名用户 =====
        if (!skipRateLimit) {
            String ip = getClientIp(request);
            LimitResult result = checkLimit(
                    "anon:" + ip, ANON_REQ_LIMIT, ANON_LINE_LIMIT, estimatedLines);
            if (!result.passed) {
                writeLimitError(response, result);
                return;
            }
        }

        request.setAttribute(ATTR_AUTH_TYPE, AUTH_TYPE_ANONYMOUS);
        request.setAttribute(ATTR_ESTIMATED_LINES, estimatedLines);
        chain.doFilter(req, res);
    }

    private AuthResult authenticateJwt(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            return AuthResult.fail("请先登录");
        }
        String token = auth.substring(7);

        if (!Boolean.TRUE.equals(jwtUtil.validateToken(token))) {
            return AuthResult.fail("登录已过期，请重新登录");
        }

        String phone;
        try {
            phone = jwtUtil.extractSubject(token);
        } catch (Exception e) {
            return AuthResult.fail("登录已过期，请重新登录");
        }
        if (phone == null || phone.isEmpty()) {
            return AuthResult.fail("登录已过期，请重新登录");
        }

        User user = userRepository.findByPhone(phone).orElse(null);
        if (user == null) {
            return AuthResult.fail("登录已过期，请重新登录");
        }

        if (user.isDisabled()) {
            return AuthResult.fail("账号已被禁用，请联系管理员");
        }

        int tokenVersion = jwtUtil.extractTokenVersion(token);
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        if (tokenVersion != currentVersion) {
            return AuthResult.fail("登录状态已失效，请重新登录");
        }

        return AuthResult.ok(user);
    }

    private LimitResult checkLimit(String key, int reqLimit, long lineLimit, int estimatedLines) {
        Counter counter = rateLimitCache.get(key, k -> new Counter());
        long now = System.currentTimeMillis();

        synchronized (counter) {
            if (now - counter.windowStart > WINDOW_MS) {
                counter.windowStart = now;
                counter.requestCount.set(0);
                counter.lineCount.set(0);
            }

            int currentReq = counter.requestCount.get();
            long currentLines = counter.lineCount.get();

            if (currentReq + 1 > reqLimit) {
                return LimitResult.fail("请求次数超限",
                        currentReq + 1, reqLimit, currentLines, lineLimit);
            }
            if (currentLines + estimatedLines > lineLimit) {
                return LimitResult.fail("返回行数超限",
                        currentReq + 1, reqLimit,
                        currentLines + estimatedLines, lineLimit);
            }

            int newReqCount = counter.requestCount.incrementAndGet();
            long newLineCount = counter.lineCount.addAndGet(estimatedLines);
            return LimitResult.ok(newReqCount, reqLimit, newLineCount, lineLimit);
        }
    }

    private int estimateLines(HttpServletRequest request, String path) {
        String limitStr = request.getParameter("limit");
        if (limitStr != null) {
            try {
                int limit = Integer.parseInt(limitStr);
                return Math.min(Math.max(limit, 1), MAX_LINES_PER_REQUEST);
            } catch (NumberFormatException e) { }
        }

        String topNStr = request.getParameter("topN");
        if (topNStr != null) {
            try {
                int topN = Integer.parseInt(topNStr);
                return Math.min(Math.max(topN, 1), MAX_LINES_PER_REQUEST);
            } catch (NumberFormatException e) { }
        }

        if (path.contains("/stock/detail/")) return 2000;
        if (path.contains("/stock-basic/list")) return 500;
        if (path.contains("/stock/filter")) return 100;
        if (path.contains("/fin/top/roe")) return 20;
        if (path.contains("/backtest-history/list")) return 20;
        if (path.contains("/factor/ranking")) return 20;

        return 100;
    }

    private boolean isJwtToken(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) return false;
        String token = auth.substring(7);
        return token.split("\\.").length == 3;
    }

    private String extractApiKey(HttpServletRequest request) {
        String key = request.getHeader("X-API-Key");
        if (key != null && !key.isEmpty()) return key;

        key = request.getParameter("apiKey");
        if (key != null && !key.isEmpty()) return key;

        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            String token = auth.substring(7);
            if (token.split("\\.").length == 3) return null;
            return token;
        }
        return null;
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(path::startsWith);
    }

    private boolean isSkipRateLimitPath(String path) {
        return SKIP_RATE_LIMIT_PATHS.stream().anyMatch(path::startsWith);
    }

    private String getClientIp(HttpServletRequest request) {
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) return xRealIp;
        return request.getRemoteAddr();
    }

    private void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"success\":false,\"message\":\"" + escapeJson(message) + "\",\"data\":null}"
        );
    }

    private void writeLimitError(HttpServletResponse response, LimitResult result)
            throws IOException {
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        String msg = "请求次数超限".equals(result.reason)
                ? "请求过于频繁（" + result.currentReq + "/" + result.maxReq + " 次/分钟），请稍后再试"
                : "返回行数超限（" + result.currentLines + "/" + result.maxLines + " 行/分钟），请稍后再试";
        response.getWriter().write(
                "{\"success\":false,\"message\":\"" + escapeJson(msg) + "\",\"data\":null}"
        );
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static class LimitResult {
        boolean passed;
        String reason;
        int currentReq;
        int maxReq;
        long currentLines;
        long maxLines;

        static LimitResult ok(int currentReq, int maxReq, long currentLines, long maxLines) {
            LimitResult r = new LimitResult();
            r.passed = true;
            r.currentReq = currentReq;
            r.maxReq = maxReq;
            r.currentLines = currentLines;
            r.maxLines = maxLines;
            return r;
        }

        static LimitResult fail(String reason, int currentReq, int maxReq,
                                long currentLines, long maxLines) {
            LimitResult r = new LimitResult();
            r.passed = false;
            r.reason = reason;
            r.currentReq = currentReq;
            r.maxReq = maxReq;
            r.currentLines = currentLines;
            r.maxLines = maxLines;
            return r;
        }
    }

    private static class AuthResult {
        boolean passed;
        String message;
        User user;

        static AuthResult ok(User user) {
            AuthResult r = new AuthResult();
            r.passed = true;
            r.user = user;
            return r;
        }

        static AuthResult fail(String message) {
            AuthResult r = new AuthResult();
            r.passed = false;
            r.message = message;
            return r;
        }
    }
}