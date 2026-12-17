package org.example.util;

import org.example.model.User;
import org.example.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 当前登录用户工具类
 *
 * 🆕 优化说明：
 *   1. 优先从 request.getAttribute("currentUser") 取用户
 *      —— ApiKeyAuthFilter 已经在 Filter 层查过用户并放进 attribute，
 *         这里直接复用，避免每次 Controller 调用都重复查库
 *   2. 兜底逻辑保留：如果 attribute 没有（比如 Filter 没跑、或者测试里直接调 Controller），
 *      自己解析 Authorization 头 + 查库
 *
 * 与 ApiKeyAuthFilter 的约定：
 *   - ATTR_CURRENT_USER = "currentUser"   → User 对象
 *   - ATTR_AUTH_TYPE    = "authType"      → "jwt" / "apiKey" / "anonymous"
 *
 * ⚠️ 注意：
 *   - Filter 层已经校验过 JWT 签名 + 过期 + tokenVersion + 用户状态
 *   - 所以这里从 attribute 取出的 User 是可信的，不需要再校验
 *   - 兜底逻辑仍然保留完整校验，保证安全
 */
@Component
public class CurrentUserUtil {

    /** 与 ApiKeyAuthFilter 保持一致的 attribute key */
    private static final String ATTR_CURRENT_USER = "currentUser";
    private static final String ATTR_AUTH_TYPE = "authType";

    private static final String AUTH_TYPE_JWT = "jwt";
    private static final String AUTH_TYPE_API_KEY = "apiKey";

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserRepository userRepository;

    /**
     * 从当前请求解析用户
     *
     * 返回 null 表示：
     *   - 未登录
     *   - token 无效 / 过期
     *   - tokenVersion 不匹配
     *   - 用户不存在 / 被禁用
     *
     * @return User 或 null
     */
    public User getCurrentUser() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return null;

            HttpServletRequest request = attrs.getRequest();

            // ===== 1. 优先从 Filter 层存的 attribute 取 =====
            Object cached = request.getAttribute(ATTR_CURRENT_USER);
            if (cached instanceof User) {
                return (User) cached;
            }

            // ===== 2. 兜底：自己解析 Authorization 头 =====
            // 场景：Filter 没跑（单元测试直接调 Controller）、或者 Filter 是匿名分支但带了 JWT
            String authType = (String) request.getAttribute(ATTR_AUTH_TYPE);

            // 如果是 API Key 认证，当前请求没有 JWT，返回 null
            // （API Key 的 user 信息在 apiKeyUserId 里，业务层自己取）
            if (AUTH_TYPE_API_KEY.equals(authType)) {
                return null;
            }

            String auth = request.getHeader("Authorization");
            if (auth == null || !auth.startsWith("Bearer ")) {
                return null;
            }

            String token = auth.substring(7);

            // 2.1 校验签名 + 过期
            if (!Boolean.TRUE.equals(jwtUtil.validateToken(token))) {
                return null;
            }

            // 2.2 提取 phone
            String phone;
            try {
                phone = jwtUtil.extractSubject(token);
            } catch (Exception e) {
                return null;
            }
            if (phone == null || phone.isEmpty()) {
                return null;
            }

            // 2.3 查用户
            User user = userRepository.findByPhone(phone).orElse(null);
            if (user == null) {
                return null;
            }

            // 2.4 用户未被禁用
            if (user.isDisabled()) {
                return null;
            }

            // 2.5 tokenVersion 一致（改密码后旧 token 失效）
            int tokenVersion = jwtUtil.extractTokenVersion(token);
            int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
            if (tokenVersion != currentVersion) {
                return null;
            }

            // 2.6 缓存到 request，避免同一请求内多次调用重复查库
            request.setAttribute(ATTR_CURRENT_USER, user);

            return user;
        } catch (Exception e) {
            return null;
        }
    }
}