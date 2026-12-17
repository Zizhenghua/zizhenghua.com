package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.example.config.ApiKeyAuthFilter;
import org.example.service.AiUsageService;
import org.example.service.ai.CodeGeneratorService;
import org.example.service.ai.DeepSeekClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "AI 代码生成", description = "自然语言生成量化策略代码")
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    @Autowired
    private CodeGeneratorService codeGeneratorService;

    @Autowired
    private DeepSeekClient deepSeekClient;

    @Autowired
    private AiUsageService aiUsageService;

    @Value("${ai.limit.anonymous:30}")
    private int anonLimit;

    @Value("${ai.limit.registered:100}")
    private int registeredLimit;

    @Operation(
            summary = "生成量化策略代码",
            description = """
                    用自然语言描述回测需求，DeepSeek 生成对应的 Python / Java 代码。

                    示例：
                    - "我想查看茅台23年到25年的布林带回测情况"
                    - "生成一个 RSI 超卖买入的策略代码"
                    - "写一个双均线金叉回测"
                    """
    )
    @PostMapping("/generate-code")
    public Map<String, Object> generateCode(@RequestBody Map<String, String> req,
                                            HttpServletRequest request) {
        String prompt = req.get("prompt");
        String language = req.getOrDefault("language", "python");

        if (prompt == null || prompt.trim().isEmpty()) {
            return fail("prompt 不能为空");
        }
        if (prompt.length() > 2000) {
            return fail("prompt 长度不能超过 2000 字符");
        }
        if (!"python".equalsIgnoreCase(language) && !"java".equalsIgnoreCase(language)) {
            return fail("language 只支持 python 或 java");
        }

        if (!deepSeekClient.isConfigured()) {
            return fail("DeepSeek API Key 未配置，请联系管理员");
        }

        // ===== 限流：按身份分层 =====
        String authType = (String) request.getAttribute(ApiKeyAuthFilter.ATTR_AUTH_TYPE);
        String identity;
        int limit;

        if (ApiKeyAuthFilter.AUTH_TYPE_JWT.equals(authType)) {
            Object userObj = request.getAttribute(ApiKeyAuthFilter.ATTR_CURRENT_USER);
            if (userObj instanceof org.example.model.User u) {
                identity = "user:" + u.getId();
            } else {
                identity = "user:unknown";
            }
            limit = registeredLimit;
        } else if (ApiKeyAuthFilter.AUTH_TYPE_API_KEY.equals(authType)) {
            Object keyId = request.getAttribute(ApiKeyAuthFilter.ATTR_API_KEY_ID);
            identity = "key:" + (keyId != null ? keyId : "unknown");
            limit = registeredLimit;
        } else {
            identity = "ip:" + getClientIp(request);
            limit = anonLimit;
        }

        long todayUsage = aiUsageService.getTodayUsage(identity);
        if (todayUsage >= limit) {
            return fail("今日 AI 额度已用完（" + todayUsage + "/" + limit + "）。"
                    + "注册后可获得 " + registeredLimit + " 次/天：https://zizhenghua.com/register");
        }

        // ===== 调用 DeepSeek =====
        try {
            String result = codeGeneratorService.generate(prompt, language);
            aiUsageService.increment(identity);

            Map<String, Object> data = new HashMap<>();
            data.put("language", language.toLowerCase());
            data.put("raw", result);
            data.put("remaining", limit - todayUsage - 1);

            return ok(data);
        } catch (Exception e) {
            log.error("[AI] 生成失败: {}", e.getMessage(), e);
            return fail("生成失败：" + e.getMessage());
        }
    }

    @Operation(summary = "AI 是否可用")
    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> data = new HashMap<>();
        data.put("configured", deepSeekClient.isConfigured());
        return ok(data);
    }

    private String getClientIp(HttpServletRequest request) {
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) return xRealIp;
        return request.getRemoteAddr();
    }

    private Map<String, Object> ok(Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", "ok");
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