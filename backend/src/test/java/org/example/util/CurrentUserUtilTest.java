package org.example.util;

import org.example.model.User;
import org.example.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * CurrentUserUtil 单元测试
 *
 * 覆盖：
 *   1. 无 request context → null
 *   2. 优先从 request.getAttribute("currentUser") 取
 *   3. 无 Authorization 头 → null
 *   4. 无效 JWT → null
 *   5. 用户不存在 → null
 *   6. 用户被禁用 → null
 *   7. tokenVersion 不匹配 → null
 *   8. API Key 认证 → null
 *   9. 兜底成功：缓存到 request
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CurrentUserUtilTest {

    @Mock private JwtUtil jwtUtil;
    @Mock private UserRepository userRepository;

    @InjectMocks private CurrentUserUtil currentUserUtil;

    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        when(jwtUtil.validateToken(anyString())).thenReturn(true);
        when(jwtUtil.extractSubject(anyString())).thenReturn("13800138000");
        when(jwtUtil.extractTokenVersion(anyString())).thenReturn(0);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    // ============================================================
    // 无 request context
    // ============================================================

    @Test
    @DisplayName("无 request context：返回 null")
    void testNoRequestContext() {
        RequestContextHolder.resetRequestAttributes();

        assertNull(currentUserUtil.getCurrentUser());
    }

    // ============================================================
    // 优先从 attribute 取
    // ============================================================

    @Test
    @DisplayName("优先从 request.getAttribute(\"currentUser\") 取：不查库")
    void testPreferAttribute() {
        User cached = new User();
        cached.setId(99L);
        cached.setPhone("13800138000");
        request.setAttribute("currentUser", cached);

        User result = currentUserUtil.getCurrentUser();

        assertNotNull(result);
        assertEquals(99L, result.getId());
        // 关键：不应该查库
        verify(userRepository, never()).findByPhone(anyString());
    }

    @Test
    @DisplayName("attribute 不是 User 类型：走兜底逻辑")
    void testAttributeNotUser() {
        request.setAttribute("currentUser", "not-a-user");
        request.addHeader("Authorization", "Bearer valid.jwt.token");

        User user = buildUser(1L, "13800138000", "ACTIVE", 0);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        User result = currentUserUtil.getCurrentUser();

        assertNotNull(result);
        assertEquals(1L, result.getId());
        verify(userRepository, times(1)).findByPhone("13800138000");
    }

    // ============================================================
    // API Key 认证
    // ============================================================

    @Test
    @DisplayName("API Key 认证：返回 null")
    void testApiKeyAuthReturnsNull() {
        request.setAttribute("authType", "apiKey");
        request.addHeader("X-API-Key", "some-key");

        assertNull(currentUserUtil.getCurrentUser());
    }

    // ============================================================
    // 无 Authorization 头
    // ============================================================

    @Test
    @DisplayName("无 Authorization 头：返回 null")
    void testNoAuthHeader() {
        assertNull(currentUserUtil.getCurrentUser());
    }

    @Test
    @DisplayName("Authorization 头格式错误：返回 null")
    void testMalformedAuthHeader() {
        request.addHeader("Authorization", "Basic abc123");

        assertNull(currentUserUtil.getCurrentUser());
    }

    // ============================================================
    // JWT 校验
    // ============================================================

    @Test
    @DisplayName("无效 JWT：返回 null")
    void testInvalidJwt() {
        when(jwtUtil.validateToken(anyString())).thenReturn(false);

        request.addHeader("Authorization", "Bearer invalid.jwt.token");

        assertNull(currentUserUtil.getCurrentUser());
    }

    @Test
    @DisplayName("用户不存在：返回 null")
    void testUserNotFound() {
        when(userRepository.findByPhone(anyString())).thenReturn(Optional.empty());

        request.addHeader("Authorization", "Bearer valid.jwt.token");

        assertNull(currentUserUtil.getCurrentUser());
    }

    @Test
    @DisplayName("用户被禁用：返回 null")
    void testUserDisabled() {
        User user = buildUser(1L, "13800138000", "DISABLED", 0);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        request.addHeader("Authorization", "Bearer valid.jwt.token");

        assertNull(currentUserUtil.getCurrentUser());
    }

    @Test
    @DisplayName("tokenVersion 不匹配：返回 null")
    void testTokenVersionMismatch() {
        User user = buildUser(1L, "13800138000", "ACTIVE", 5);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.extractTokenVersion(anyString())).thenReturn(3);

        request.addHeader("Authorization", "Bearer valid.jwt.token");

        assertNull(currentUserUtil.getCurrentUser());
    }

    // ============================================================
    // 兜底成功
    // ============================================================

    @Test
    @DisplayName("兜底成功：返回 user 并缓存到 request")
    void testFallbackSuccessAndCache() {
        User user = buildUser(1L, "13800138000", "ACTIVE", 0);
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        request.addHeader("Authorization", "Bearer valid.jwt.token");

        User result = currentUserUtil.getCurrentUser();

        assertNotNull(result);
        assertEquals(1L, result.getId());

        // 关键：应该缓存到 request
        Object cached = request.getAttribute("currentUser");
        assertNotNull(cached);
        assertEquals(1L, ((User) cached).getId());

        // 第二次调用：不再查库
        User second = currentUserUtil.getCurrentUser();
        assertNotNull(second);
        verify(userRepository, times(1)).findByPhone("13800138000");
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
}