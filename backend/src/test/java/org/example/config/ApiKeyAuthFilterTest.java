package org.example.config;

import org.example.model.ApiKey;
import org.example.model.User;
import org.example.repository.UserRepository;
import org.example.service.ApiKeyService;
import org.example.service.ApiUsageService;
import org.example.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * ApiKeyAuthFilter 单元测试
 *
 * 覆盖：
 *   1. 公开路径跳过鉴权（但仍走匿名逻辑）
 *   2. 无 Authorization 头 → 匿名放行
 *   3. 有效 JWT → 放行 + currentUser 有值
 *   4. 无效 JWT（签名错 / 过期）→ 401
 *   5. 用户不存在 → 401
 *   6. 用户被禁用 → 401
 *   7. tokenVersion 不匹配 → 401
 *   8. API Key 有效 → 放行 + apiKeyUserId 有值
 *   9. API Key 无效 / 禁用 / 过期 → 401
 *  10. 匿名请求限流（10 次/分钟）
 *  11. 行数超限（10,000 行/分钟）→ 429
 *
 * ⚠️ 用纯 Mockito，不依赖 Spring 上下文
 * ⚠️ 匿名限流配置：
 *      - ANON_REQ_LIMIT  = 10
 *      - ANON_LINE_LIMIT = 10_000
 *    如果生产改了这两个常量，测试里的循环次数也要同步改
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApiKeyAuthFilterTest {

    @Mock private ApiKeyService apiKeyService;
    @Mock private ApiUsageService apiUsageService;
    @Mock private JwtUtil jwtUtil;
    @Mock private UserRepository userRepository;

    @InjectMocks private ApiKeyAuthFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    /** 与 ApiKeyAuthFilter 常量保持一致 */
    private static final int ANON_REQ_LIMIT = 10;
    private static final long ANON_LINE_LIMIT = 10_000L;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();

        // 默认：所有 JWT 校验通过
        when(jwtUtil.validateToken(anyString())).thenReturn(true);
        when(jwtUtil.extractSubject(anyString())).thenReturn("13800138000");
        when(jwtUtil.extractTokenVersion(anyString())).thenReturn(0);
    }

    // ============================================================
    // 公开路径
    // ============================================================

    @Test
    @DisplayName("公开路径 /api/auth/login：跳过鉴权，走匿名逻辑")
    void testPublicPathSkipsAuth() throws Exception {
        request.setRequestURI("/api/auth/login");
        request.setMethod("POST");

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("anonymous", request.getAttribute("authType"));
        assertNotNull(chain.getRequest());
    }

    @Test
    @DisplayName("非 /api/* 路径：直接放行")
    void testNonApiPathSkipsFilter() throws Exception {
        request.setRequestURI("/actuator/health");

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    // ============================================================
    // 匿名
    // ============================================================

    @Test
    @DisplayName("无 Authorization 头：匿名放行")
    void testAnonymousPass() throws Exception {
        request.setRequestURI("/api/stock/ranking");

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("anonymous", request.getAttribute("authType"));
        assertNull(request.getAttribute("currentUser"));
        assertNotNull(chain.getRequest());
    }

    // ============================================================
    // JWT
    // ============================================================

    @Test
    @DisplayName("有效 JWT：放行 + currentUser 有值")
    void testValidJwtPass() throws Exception {
        User user = buildUser(1L, "13800138000", "ACTIVE", 0);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        request.setRequestURI("/api/backtest-history/list");
        request.addHeader("Authorization", "Bearer valid.jwt.token");

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("jwt", request.getAttribute("authType"));
        assertNotNull(request.getAttribute("currentUser"));
        assertEquals(1L, ((User) request.getAttribute("currentUser")).getId());
        assertNotNull(chain.getRequest());
    }

    @Test
    @DisplayName("JWT 签名/过期校验失败：401")
    void testInvalidJwtReturns401() throws Exception {
        when(jwtUtil.validateToken(anyString())).thenReturn(false);

        request.setRequestURI("/api/backtest-history/list");
        request.addHeader("Authorization", "Bearer invalid.jwt.token");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("登录已过期"));
        assertNull(chain.getRequest());
    }

    @Test
    @DisplayName("JWT 有效但用户不存在：401")
    void testJwtUserNotFound() throws Exception {
        when(userRepository.findByPhone(anyString())).thenReturn(Optional.empty());

        request.setRequestURI("/api/backtest-history/list");
        request.addHeader("Authorization", "Bearer valid.jwt.token");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("登录已过期"));
    }

    @Test
    @DisplayName("JWT 有效但用户被禁用：401")
    void testJwtUserDisabled() throws Exception {
        User user = buildUser(1L, "13800138000", "DISABLED", 0);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        request.setRequestURI("/api/backtest-history/list");
        request.addHeader("Authorization", "Bearer valid.jwt.token");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("账号已被禁用"));
    }

    @Test
    @DisplayName("JWT 有效但 tokenVersion 不匹配：401")
    void testJwtTokenVersionMismatch() throws Exception {
        User user = buildUser(1L, "13800138000", "ACTIVE", 5);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.extractTokenVersion(anyString())).thenReturn(3);

        request.setRequestURI("/api/backtest-history/list");
        request.addHeader("Authorization", "Bearer valid.jwt.token");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("登录状态已失效"));
    }

    // ============================================================
    // API Key
    // ============================================================

    @Test
    @DisplayName("有效 API Key：放行 + apiKeyUserId 有值")
    void testValidApiKeyPass() throws Exception {
        ApiKey key = buildApiKey(100L, 1L, true, null);
        when(apiKeyService.findByApiKey("valid-key")).thenReturn(Optional.of(key));
        when(apiUsageService.getTodayUsage("valid-key")).thenReturn(10L);
        when(apiUsageService.getMonthUsage("valid-key")).thenReturn(100L);

        request.setRequestURI("/api/stock/ranking");
        request.addHeader("X-API-Key", "valid-key");

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("apiKey", request.getAttribute("authType"));
        assertEquals(1L, request.getAttribute("apiKeyUserId"));
        assertEquals(100L, request.getAttribute("apiKeyId"));
        verify(apiUsageService, times(1)).increment("valid-key");
    }

    @Test
    @DisplayName("无效 API Key：401")
    void testInvalidApiKey() throws Exception {
        when(apiKeyService.findByApiKey("bad-key")).thenReturn(Optional.empty());

        request.setRequestURI("/api/stock/ranking");
        request.addHeader("X-API-Key", "bad-key");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("API Key 无效"));
    }

    @Test
    @DisplayName("API Key 被禁用：401")
    void testDisabledApiKey() throws Exception {
        ApiKey key = buildApiKey(100L, 1L, false, null);
        when(apiKeyService.findByApiKey("disabled-key")).thenReturn(Optional.of(key));

        request.setRequestURI("/api/stock/ranking");
        request.addHeader("X-API-Key", "disabled-key");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("API Key 已被禁用"));
    }

    @Test
    @DisplayName("API Key 已过期：401")
    void testExpiredApiKey() throws Exception {
        ApiKey key = buildApiKey(100L, 1L, true, LocalDateTime.now().minusDays(1));
        when(apiKeyService.findByApiKey("expired-key")).thenReturn(Optional.of(key));

        request.setRequestURI("/api/stock/ranking");
        request.addHeader("X-API-Key", "expired-key");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("API Key 已过期"));
    }

    @Test
    @DisplayName("API Key 今日配额用完：429")
    void testApiKeyDailyQuotaExceeded() throws Exception {
        ApiKey key = buildApiKey(100L, 1L, true, null);
        key.setDailyLimit(100);
        when(apiKeyService.findByApiKey("quota-key")).thenReturn(Optional.of(key));
        when(apiUsageService.getTodayUsage("quota-key")).thenReturn(100L);

        request.setRequestURI("/api/stock/ranking");
        request.addHeader("X-API-Key", "quota-key");

        filter.doFilter(request, response, chain);

        assertEquals(429, response.getStatus());
        assertTrue(response.getContentAsString().contains("今日配额已用完"));
    }

    // ============================================================
    // 限流
    // ============================================================

    @Test
    @DisplayName("匿名请求超过 10 次/分钟：429")
    void testAnonymousRateLimit() throws Exception {
        request.setRequestURI("/api/stock/ranking");
        request.setRemoteAddr("10.0.0.1");

        // 前 10 次放行
        for (int i = 0; i < ANON_REQ_LIMIT; i++) {
            MockHttpServletResponse resp = new MockHttpServletResponse();
            MockFilterChain c = new MockFilterChain();
            filter.doFilter(request, resp, c);
            assertEquals(200, resp.getStatus(), "第 " + (i + 1) + " 次应该放行");
        }

        // 第 11 次限流
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain c = new MockFilterChain();
        filter.doFilter(request, resp, c);

        assertEquals(429, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("请求过于频繁"));
    }

    @Test
    @DisplayName("行数超限返回 429")
    void testLineLimitReturns429() throws Exception {
        request.setRequestURI("/api/stock/detail/600519");
        request.setRemoteAddr("10.0.0.3");

        // 🆕 每次 2000 行，5 次 = 10,000 行（刚好等于上限）
        // 第 6 次：10,000 + 2,000 = 12,000 > 10,000，行数超限
        // 此时请求次数只有 6，远小于 10，不会被请求次数拦截
        request.setParameter("limit", "2000");

        // 前 5 次放行（正好 10,000 行）
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse resp = new MockHttpServletResponse();
            filter.doFilter(request, resp, new MockFilterChain());
            assertEquals(200, resp.getStatus(), "第 " + (i + 1) + " 次应该放行");
        }

        // 第 6 次：行数超限
        MockHttpServletResponse resp6 = new MockHttpServletResponse();
        filter.doFilter(request, resp6, new MockFilterChain());
        assertEquals(429, resp6.getStatus());
        assertTrue(resp6.getContentAsString().contains("返回行数超限"));
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    private User buildUser(Long id, String phone, String status, int tokenVersion) {
        User u = new User();
        u.setId(id);
        u.setPhone(phone);
        u.setStatus(status);
        u.setTokenVersion(tokenVersion);
        return u;
    }

    private ApiKey buildApiKey(Long id, Long userId, boolean enabled, LocalDateTime expiresAt) {
        ApiKey k = new ApiKey();
        k.setId(id);
        k.setUserId(userId);
        k.setApiKey("test-key-" + id);
        k.setEnabled(enabled);
        k.setExpiresAt(expiresAt);
        k.setDailyLimit(1000);
        k.setMonthlyLimit(10000);
        return k;
    }
}