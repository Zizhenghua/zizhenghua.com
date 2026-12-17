package org.example.controller;

import org.example.dto.RefreshRequest;
import org.example.model.User;
import org.example.repository.UserRepository;
import org.example.util.CurrentUserUtil;
import org.example.util.JwtUtil;
import org.example.util.SmsCodeStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock private UserRepository userRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private CurrentUserUtil currentUserUtil;
    @Mock private SmsCodeStore smsCodeStore;

    @InjectMocks private AuthController authController;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    // ============================================================
    // 注册
    // ============================================================

    @Test
    @DisplayName("注册成功")
    void testRegisterSuccess() {
        Map<String, String> req = Map.of(
                "phone", "13800138000",
                "password", "123456",
                "nickname", "测试用户",
                "code", "123456"
        );

        when(smsCodeStore.verify("13800138000", "123456")).thenReturn(true);
        when(userRepository.existsByPhone("13800138000")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenReturn(new User());

        Map<String, Object> result = authController.register(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals("注册成功", result.get("message"));
        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    @DisplayName("注册失败：手机号格式错误")
    void testRegisterInvalidPhone() {
        Map<String, String> req = Map.of(
                "phone", "123",
                "password", "123456",
                "code", "123456"
        );

        Map<String, Object> result = authController.register(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("手机号格式错误", result.get("message"));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("注册失败：密码太短")
    void testRegisterPasswordTooShort() {
        Map<String, String> req = Map.of(
                "phone", "13800138000",
                "password", "123",
                "code", "123456"
        );

        Map<String, Object> result = authController.register(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("密码长度至少6位", result.get("message"));
    }

    @Test
    @DisplayName("注册失败：验证码错误")
    void testRegisterWrongCode() {
        Map<String, String> req = Map.of(
                "phone", "13800138000",
                "password", "123456",
                "code", "000000"
        );

        when(smsCodeStore.verify("13800138000", "000000")).thenReturn(false);

        Map<String, Object> result = authController.register(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("验证码错误或已过期", result.get("message"));
    }

    @Test
    @DisplayName("注册失败：手机号已注册")
    void testRegisterDuplicatePhone() {
        Map<String, String> req = Map.of(
                "phone", "13800138000",
                "password", "123456",
                "code", "123456"
        );

        when(smsCodeStore.verify("13800138000", "123456")).thenReturn(true);
        when(userRepository.existsByPhone("13800138000")).thenReturn(true);

        Map<String, Object> result = authController.register(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("手机号已注册", result.get("message"));
    }

    // ============================================================
    // 登录
    // ============================================================

    @Test
    @DisplayName("登录成功：返回 accessToken / refreshToken")
    @SuppressWarnings("unchecked")
    void testLoginSuccess() {
        User user = new User();
        user.setId(1L);
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("123456"));
        user.setNickname("测试用户");
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(0);

        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.generateAccessToken(eq("13800138000"), anyInt())).thenReturn("access-token-xxx");
        when(jwtUtil.generateRefreshToken(eq("13800138000"), anyInt())).thenReturn("refresh-token-xxx");

        Map<String, String> req = Map.of("phone", "13800138000", "password", "123456");
        Map<String, Object> result = authController.login(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals("登录成功", result.get("message"));

        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("access-token-xxx", data.get("accessToken"));
        assertEquals("refresh-token-xxx", data.get("refreshToken"));
        assertEquals("13800138000", data.get("phone"));
        assertEquals(1L, data.get("userId"));
        assertEquals("测试用户", data.get("nickname"));
        assertEquals("USER", data.get("role"));
    }

    @Test
    @DisplayName("登录失败：密码错误")
    void testLoginWrongPassword() {
        User user = new User();
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("correct-password"));
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(0);

        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        Map<String, String> req = Map.of("phone", "13800138000", "password", "wrong-password");
        Map<String, Object> result = authController.login(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("手机号或密码错误", result.get("message"));
        // 失败次数 +1
        assertEquals(1, user.getFailedLoginAttempts());
        verify(userRepository, times(1)).save(user);
    }

    @Test
    @DisplayName("登录失败：账号已锁定")
    void testLoginLockedAccount() {
        User user = new User();
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("123456"));
        user.setLockedUntil(LocalDateTime.now().plusMinutes(10));
        user.setFailedLoginAttempts(0);

        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        Map<String, String> req = Map.of("phone", "13800138000", "password", "123456");
        Map<String, Object> result = authController.login(req);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("账号已锁定"));
    }

    @Test
    @DisplayName("连续失败 5 次：账号锁定")
    void testLoginLockAfter5Failures() {
        User user = new User();
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("correct-password"));
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(4); // 已经失败 4 次

        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));

        Map<String, String> req = Map.of("phone", "13800138000", "password", "wrong");
        Map<String, Object> result = authController.login(req);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("账号已锁定"));
        assertNotNull(user.getLockedUntil());
        assertTrue(user.getLockedUntil().isAfter(LocalDateTime.now()));
        // 锁定后失败次数重置为 0
        assertEquals(0, user.getFailedLoginAttempts());
    }

    @Test
    @DisplayName("登录成功：重置失败次数")
    void testLoginResetsFailedAttempts() {
        User user = new User();
        user.setId(1L);
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("123456"));
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(3);      // 之前失败 3 次
        user.setLockedUntil(null);

        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.generateAccessToken(anyString(), anyInt())).thenReturn("access");
        when(jwtUtil.generateRefreshToken(anyString(), anyInt())).thenReturn("refresh");

        Map<String, String> req = Map.of("phone", "13800138000", "password", "123456");
        Map<String, Object> result = authController.login(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals(0, user.getFailedLoginAttempts());
        assertNull(user.getLockedUntil());
    }

    @Test
    @DisplayName("登录失败：用户不存在（防枚举）")
    void testLoginUserNotFound() {
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.empty());

        Map<String, String> req = Map.of("phone", "13800138000", "password", "123456");
        Map<String, Object> result = authController.login(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("手机号或密码错误", result.get("message"));
    }

    // ============================================================
    // 刷新 Token
    // ============================================================

    @Test
    @DisplayName("刷新成功：返回新 accessToken")
    @SuppressWarnings("unchecked")
    void testRefreshSuccess() {
        User user = new User();
        user.setPhone("13800138000");
        user.setTokenVersion(0);

        when(jwtUtil.validateRefreshToken("refresh-xxx")).thenReturn(true);
        when(jwtUtil.extractSubject("refresh-xxx")).thenReturn("13800138000");
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.extractTokenVersion("refresh-xxx")).thenReturn(0);
        when(jwtUtil.generateAccessToken("13800138000", 0)).thenReturn("new-access");

        RefreshRequest req = new RefreshRequest();
        req.setRefreshToken("refresh-xxx");

        Map<String, Object> result = authController.refresh(req);

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("new-access", data.get("accessToken"));
    }

    @Test
    @DisplayName("刷新失败：无效 refreshToken")
    void testRefreshInvalidToken() {
        when(jwtUtil.validateRefreshToken("bad-token")).thenReturn(false);

        RefreshRequest req = new RefreshRequest();
        req.setRefreshToken("bad-token");

        Map<String, Object> result = authController.refresh(req);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("Refresh Token"));
    }

    @Test
    @DisplayName("刷新失败：改密码后旧 refreshToken 失效")
    void testRefreshAfterPasswordChange() {
        User user = new User();
        user.setPhone("13800138000");
        user.setTokenVersion(5);  // 改过 5 次密码

        when(jwtUtil.validateRefreshToken("old-refresh")).thenReturn(true);
        when(jwtUtil.extractSubject("old-refresh")).thenReturn("13800138000");
        when(userRepository.findByPhone("13800138000")).thenReturn(Optional.of(user));
        when(jwtUtil.extractTokenVersion("old-refresh")).thenReturn(3);  // token 里 tv=3，不一致

        RefreshRequest req = new RefreshRequest();
        req.setRefreshToken("old-refresh");

        Map<String, Object> result = authController.refresh(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("登录状态已失效，请重新登录", result.get("message"));
    }

    // ============================================================
    // 修改密码
    // ============================================================

    @Test
    @DisplayName("改密码成功：tokenVersion +1，重置失败次数")
    void testUpdatePasswordSuccess() {
        User user = new User();
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("old-password"));
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(3);
        user.setLockedUntil(LocalDateTime.now().plusMinutes(5));

        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, String> req = Map.of("oldPassword", "old-password", "newPassword", "new-password");
        Map<String, Object> result = authController.updatePassword(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals(1, user.getTokenVersion());            // +1
        assertEquals(0, user.getFailedLoginAttempts());      // 重置
        assertNull(user.getLockedUntil());                   // 清除锁定
        verify(userRepository, times(1)).save(user);
    }

    @Test
    @DisplayName("改密码失败：旧密码错误")
    void testUpdatePasswordWrongOld() {
        User user = new User();
        user.setPhone("13800138000");
        user.setPassword(encoder.encode("correct-old"));

        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, String> req = Map.of("oldPassword", "wrong-old", "newPassword", "new-password");
        Map<String, Object> result = authController.updatePassword(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("旧密码错误", result.get("message"));
    }

    @Test
    @DisplayName("改密码失败：未登录")
    void testUpdatePasswordNotLoggedIn() {
        when(currentUserUtil.getCurrentUser()).thenReturn(null);

        Map<String, String> req = Map.of("oldPassword", "old", "newPassword", "new");
        Map<String, Object> result = authController.updatePassword(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("请先登录", result.get("message"));
    }

    // ============================================================
    // 获取 profile
    // ============================================================

    @Test
    @DisplayName("获取 profile 成功")
    @SuppressWarnings("unchecked")
    void testGetProfileSuccess() {
        User user = new User();
        user.setId(1L);
        user.setPhone("13800138000");
        user.setNickname("测试用户");
        user.setCreatedAt(LocalDateTime.of(2024, 1, 1, 0, 0));
        user.setUpdatedAt(LocalDateTime.of(2024, 6, 1, 0, 0));

        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, Object> result = authController.getProfile();

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals(1L, data.get("userId"));
        assertEquals("13800138000", data.get("phone"));
        assertEquals("测试用户", data.get("nickname"));
    }

    @Test
    @DisplayName("获取 profile 失败：未登录")
    void testGetProfileNotLoggedIn() {
        when(currentUserUtil.getCurrentUser()).thenReturn(null);

        Map<String, Object> result = authController.getProfile();

        assertFalse((Boolean) result.get("success"));
        assertEquals("请先登录", result.get("message"));
    }
}