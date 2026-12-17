package org.example.controller;

import com.aliyun.dypnsapi20170525.Client;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeRequest;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponse;
import com.aliyun.teaopenapi.models.Config;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PostConstruct;
import org.example.model.User;
import org.example.repository.UserRepository;
import org.example.util.SmsCodeStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Tag(name = "认证", description = "短信验证码与密码重置")
@RestController
@RequestMapping("/api/auth")
public class SmsController {

    private static final Logger log = LoggerFactory.getLogger(SmsController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SmsCodeStore smsCodeStore;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${aliyun.sms.access-key-id:}")
    private String accessKeyId;

    @Value("${aliyun.sms.access-key-secret:}")
    private String accessKeySecret;

    @Value("${aliyun.sms.sign-name}")
    private String signName;

    @Value("${aliyun.sms.template-code}")
    private String templateCode;

    @PostConstruct
    public void checkConfig() {
        // 🆕 System.out.println → log.info，配置信息不敏感，用 info 级别
        log.info("========== SMS 配置检查 ==========");
        log.info("[SMS] signName     = [{}]", signName);
        log.info("[SMS] templateCode = [{}]", templateCode);
        log.info("[SMS] accessKeyId  = [{}]",
                accessKeyId == null || accessKeyId.trim().isEmpty() ? "未配置" : "已配置");
        log.info("==================================");
    }

    @Operation(
            summary = "发送短信验证码",
            description = "数据源：users（校验手机号是否已注册）、阿里云短信、内存验证码缓存。验证码 5 分钟有效，同一手机号重新发送会覆盖旧验证码。"
    )
    @PostMapping("/send-sms")
    public Map<String, Object> sendSms(@RequestBody Map<String, String> request) {
        if (accessKeyId == null || accessKeyId.trim().isEmpty()
                || accessKeySecret == null || accessKeySecret.trim().isEmpty()) {
            return fail("短信服务未配置");
        }

        String phone = request.get("phone");
        String scene = request.getOrDefault("scene", "reset");

        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            return fail("手机号格式错误");
        }

        if ("reset".equals(scene)) {
            if (!userRepository.existsByPhone(phone)) {
                return fail("该手机号未注册");
            }
        } else if ("register".equals(scene)) {
            if (userRepository.existsByPhone(phone)) {
                return fail("该手机号已注册");
            }
        } else {
            return fail("无效的场景参数");
        }

        String code = String.format("%06d", SECURE_RANDOM.nextInt(1000000));

        try {
            sendSmsVerifyCode(phone, code);
        } catch (Exception e) {
            // 🆕 printStackTrace → log.error
            log.error("[SMS] 发送验证码失败，phone={}, scene={}: {}",
                    phone, scene, e.getMessage(), e);
            String errMsg = e.getMessage();
            if (errMsg != null && errMsg.contains("check frequency failed")) {
                return fail("发送过于频繁，请 1 分钟后再试");
            }
            return fail("短信发送失败：" + errMsg);
        }

        smsCodeStore.put(phone, code);

        return ok("验证码已发送", Map.of());
    }

    @Operation(
            summary = "重置密码",
            description = "数据源：users 和内存验证码缓存。验证码校验成功后更新 BCrypt 密码并递增 tokenVersion，使旧 JWT 失效。"
    )
    @PostMapping("/reset-password")
    public Map<String, Object> resetPassword(@RequestBody Map<String, String> request) {
        String phone = request.get("phone");
        String code = request.get("code");
        String newPassword = request.get("newPassword");

        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            return fail("手机号格式错误");
        }
        if (newPassword == null || newPassword.length() < 6) {
            return fail("密码长度至少6位");
        }

        if (!smsCodeStore.verify(phone, code)) {
            return fail("验证码错误或已过期");
        }

        User user = userRepository.findByPhone(phone).orElse(null);
        if (user == null) {
            return fail("用户不存在");
        }

        user.setPassword(encoder.encode(newPassword));
        user.setUpdatedAt(LocalDateTime.now());
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        userRepository.save(user);

        return ok("密码重置成功", Map.of());
    }

    private void sendSmsVerifyCode(String phone, String code) throws Exception {
        Config config = new Config()
                .setAccessKeyId(accessKeyId)
                .setAccessKeySecret(accessKeySecret)
                .setRegionId("cn-hangzhou");

        Client client = new Client(config);

        String templateParam = "{\"code\":\"" + code + "\",\"min\":\"5\"}";

        SendSmsVerifyCodeRequest request = new SendSmsVerifyCodeRequest()
                .setPhoneNumber(phone)
                .setSignName(signName)
                .setTemplateCode(templateCode)
                .setTemplateParam(templateParam)
                .setValidTime(5L);

        SendSmsVerifyCodeResponse response = client.sendSmsVerifyCode(request);
        String respCode = response.getBody().getCode();
        if (!"OK".equals(respCode)) {
            throw new RuntimeException("短信发送失败: " + response.getBody().getMessage());
        }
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
