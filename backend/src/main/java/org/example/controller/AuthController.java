package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.dto.RefreshRequest;
import org.example.model.User;
import org.example.repository.UserRepository;
import org.example.service.ApiKeyService;
import org.example.util.CurrentUserUtil;
import org.example.util.JwtUtil;
import org.example.util.SmsCodeStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Tag(name = "认证", description = "注册、登录、JWT 刷新、账号资料和短信验证码")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private CurrentUserUtil currentUserUtil;

    @Autowired
    private SmsCodeStore smsCodeStore;

    /** API Key 服务 */
    @Autowired
    private ApiKeyService apiKeyService;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    // ===== 注册 =====
    @Operation(
            summary = "手机号注册",
            description = "数据源：users。校验手机号、密码和短信验证码；密码使用 BCrypt 哈希；注册成功后生成默认 API Key。"
    )
    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> req) {
        String phone = req.get("phone");
        String password = req.get("password");
        String nickname = req.get("nickname");
        String code = req.get("code");

        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            return fail("手机号格式错误");
        }
        if (password == null || password.length() < 6) {
            return fail("密码长度至少6位");
        }
        if (code == null || code.trim().isEmpty()) {
            return fail("请输入验证码");
        }
        if (!smsCodeStore.verify(phone, code)) {
            return fail("验证码错误或已过期");
        }
        if (userRepository.existsByPhone(phone)) {
            return fail("手机号已注册");
        }

        User user = new User();
        user.setPhone(phone);
        user.setPassword(encoder.encode(password));
        user.setNickname(nickname != null && !nickname.trim().isEmpty() ? nickname.trim() : phone);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        user.setTokenVersion(0);
        user.setFailedLoginAttempts(0);
        user.setRole("USER");
        user.setStatus("ACTIVE");
        userRepository.save(user);

        try {
            apiKeyService.generateDefaultKey(user.getId());
        } catch (Exception e) {
            System.err.println("[Auth] 生成默认 API Key 失败: " + e.getMessage());
        }

        return ok("注册成功", Map.of());
    }

    // ===== 登录 =====
    @Operation(
            summary = "账号登录",
            description = "数据源：users。校验 BCrypt 密码；连续失败达到 5 次后锁定 15 分钟；返回 accessToken、refreshToken 和用户信息。"
    )
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> req) {
        String phone = req.get("phone");
        String password = req.get("password");

        if (phone == null || phone.trim().isEmpty()) {
            return fail("请输入手机号");
        }
        if (password == null || password.isEmpty()) {
            return fail("请输入密码");
        }

        User user = userRepository.findByPhone(phone).orElse(null);

        if (user != null && user.getLockedUntil() != null
                && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            long minutes = Duration.between(LocalDateTime.now(), user.getLockedUntil()).toMinutes() + 1;
            return fail("账号已锁定，请 " + minutes + " 分钟后再试");
        }

        if (user != null && user.isDisabled()) {
            return fail("账号已被禁用，请联系管理员");
        }

        if (user == null || !encoder.matches(password, user.getPassword())) {
            if (user != null) {
                int attempts = user.getFailedLoginAttempts() == null ? 0 : user.getFailedLoginAttempts();
                attempts++;
                user.setFailedLoginAttempts(attempts);

                if (attempts >= MAX_FAILED_ATTEMPTS) {
                    user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
                    user.setFailedLoginAttempts(0);
                    userRepository.save(user);
                    return fail("密码错误次数过多，账号已锁定 " + LOCK_MINUTES + " 分钟");
                }
                userRepository.save(user);
            }
            return fail("手机号或密码错误");
        }

        if ((user.getFailedLoginAttempts() != null && user.getFailedLoginAttempts() > 0)
                || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
        }

        user.setLastLoginAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        int tv = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String accessToken = jwtUtil.generateAccessToken(phone, tv);
        String refreshToken = jwtUtil.generateRefreshToken(phone, tv);

        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", accessToken);
        data.put("refreshToken", refreshToken);
        data.put("phone", phone);
        data.put("userId", user.getId());
        data.put("nickname", user.getNickname() != null ? user.getNickname() : phone);
        data.put("role", user.getRole() != null ? user.getRole() : "USER");

        return ok("登录成功", data);
    }

    // ===== 刷新 Token =====
    @Hidden   // 🆕
    @PostMapping("/refresh")
    public Map<String, Object> refresh(@RequestBody RefreshRequest request) {
        String refreshToken = request.getRefreshToken();

        if (!jwtUtil.validateRefreshToken(refreshToken)) {
            return fail("Refresh Token 无效或已过期，请重新登录");
        }

        String phone = jwtUtil.extractSubject(refreshToken);
        User user = userRepository.findByPhone(phone).orElse(null);
        if (user == null) {
            return fail("用户不存在，请重新登录");
        }

        if (user.isDisabled()) {
            return fail("账号已被禁用，请联系管理员");
        }

        int tokenTv = jwtUtil.extractTokenVersion(refreshToken);
        int currentTv = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        if (tokenTv != currentTv) {
            return fail("登录状态已失效，请重新登录");
        }

        String newAccessToken = jwtUtil.generateAccessToken(phone, currentTv);

        return ok("刷新成功", Map.of("accessToken", newAccessToken));
    }

    // ===== 修改昵称 =====
    @Hidden   // 🆕
    @PostMapping("/update-nickname")
    public Map<String, Object> updateNickname(@RequestBody Map<String, String> req) {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return fail("请先登录");
        }

        String nickname = req.get("nickname");
        if (nickname == null || nickname.trim().isEmpty()) {
            return fail("昵称不能为空");
        }
        if (nickname.trim().length() > 20) {
            return fail("昵称长度不能超过20个字符");
        }

        user.setNickname(nickname.trim());
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        return ok("昵称修改成功", Map.of("nickname", user.getNickname()));
    }

    // ===== 修改密码 =====
    @Hidden   // 🆕
    @PostMapping("/update-password")
    public Map<String, Object> updatePassword(@RequestBody Map<String, String> req) {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return fail("请先登录");
        }

        String oldPassword = req.get("oldPassword");
        String newPassword = req.get("newPassword");

        if (oldPassword == null || oldPassword.trim().isEmpty()) {
            return fail("请输入旧密码");
        }
        if (newPassword == null || newPassword.length() < 6) {
            return fail("新密码长度至少6位");
        }
        if (oldPassword.equals(newPassword)) {
            return fail("新密码不能与旧密码相同");
        }
        if (!encoder.matches(oldPassword, user.getPassword())) {
            return fail("旧密码错误");
        }

        user.setPassword(encoder.encode(newPassword));
        user.setUpdatedAt(LocalDateTime.now());
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        return ok("密码修改成功，请重新登录", Map.of());
    }

    // ===== 获取当前账号信息 =====
    @Operation(
            summary = "当前账号信息",
            description = "数据源：users。JWT 认证通过后返回当前账号资料。"
    )
    @GetMapping("/profile/me")
    public Map<String, Object> getProfile() {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return fail("请先登录");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("phone", user.getPhone());
        data.put("nickname", user.getNickname());
        data.put("role", user.getRole());
        data.put("status", user.getStatus());
        data.put("createdAt", user.getCreatedAt() != null ? user.getCreatedAt().toString() : null);
        data.put("updatedAt", user.getUpdatedAt() != null ? user.getUpdatedAt().toString() : null);
        data.put("lastLoginAt", user.getLastLoginAt() != null ? user.getLastLoginAt().toString() : null);

        return ok("ok", data);
    }

    // ===== 账号注销 =====
    @Hidden   // 🆕
    @DeleteMapping("/account")
    public Map<String, Object> deleteAccount(@RequestBody Map<String, String> req) {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return fail("请先登录");
        }

        String password = req.get("password");
        if (password == null || !encoder.matches(password, user.getPassword())) {
            return fail("密码错误");
        }

        if (user.isAdmin()) {
            return fail("管理员账号不能注销，请联系其他管理员");
        }

        apiKeyService.deleteAllByUser(user.getId());
        userRepository.delete(user);

        return ok("账号已注销", Map.of());
    }

    private Map<String, Object> ok(String message, Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", message);
        r.put("data", data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", false);
        r.put("message", message);
        r.put("data", null);
        return r;
    }
}
