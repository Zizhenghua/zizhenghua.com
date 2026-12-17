package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.exception.UnauthorizedException;
import org.example.model.ApiKey;
import org.example.model.User;
import org.example.service.ApiKeyService;
import org.example.service.ApiUsageService;
import org.example.util.CurrentUserUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Tag(name = "API Key", description = "用户 API Key 管理")
@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private ApiUsageService apiUsageService;

    @Autowired
    private CurrentUserUtil currentUserUtil;

    private User requireLogin() {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            throw new UnauthorizedException();
        }
        return user;
    }

    @Operation(summary = "列出我的 API Key")
    @GetMapping("/list")
    public Map<String, Object> list() {
        User user = requireLogin();
        List<ApiKey> keys = apiKeyService.listByUser(user.getId());

        List<Map<String, Object>> items = new ArrayList<>();
        for (ApiKey k : keys) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", k.getId());
            m.put("name", k.getName());
            m.put("apiKey", maskKey(k.getApiKey()));
            m.put("enabled", k.getEnabled());
            m.put("dailyLimit", k.getDailyLimit());
            m.put("monthlyLimit", k.getMonthlyLimit());
            m.put("todayUsage", apiUsageService.getTodayUsage(k.getApiKey()));
            m.put("monthUsage", apiUsageService.getMonthUsage(k.getApiKey()));
            m.put("createdAt", k.getCreatedAt() != null ? k.getCreatedAt().toString() : null);
            m.put("lastUsedAt", k.getLastUsedAt() != null ? k.getLastUsedAt().toString() : null);
            m.put("expiresAt", k.getExpiresAt() != null ? k.getExpiresAt().toString() : null);
            items.add(m);
        }

        return ok("ok", items);
    }

    @Operation(summary = "查询指定 Key 的用量")
    @GetMapping("/{id}/usage")
    public Map<String, Object> getUsage(
            @Parameter(description = "Key ID")
            @PathVariable Long id,
            @Parameter(description = "最近天数", example = "7")
            @RequestParam(defaultValue = "7") int days) {
        User user = requireLogin();
        ApiKey key = apiKeyService.getByIdAndUser(user.getId(), id);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", apiUsageService.getTodayUsage(key.getApiKey()));
        data.put("month", apiUsageService.getMonthUsage(key.getApiKey()));
        data.put("dailyLimit", key.getDailyLimit());
        data.put("monthlyLimit", key.getMonthlyLimit());
        data.put("daily", apiUsageService.getDailyUsage(key.getApiKey(), Math.min(days, 60)));
        return ok("ok", data);
    }

    @Operation(summary = "创建新 API Key")
    @PostMapping("/create")
    public Map<String, Object> create(@RequestBody Map<String, String> req) {
        User user = requireLogin();
        String name = req.get("name");

        ApiKey key = apiKeyService.generateKey(user.getId(), name);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", key.getId());
        data.put("name", key.getName());
        data.put("apiKey", key.getApiKey());
        data.put("enabled", key.getEnabled());
        data.put("dailyLimit", key.getDailyLimit());
        data.put("monthlyLimit", key.getMonthlyLimit());

        return ok("创建成功，请立即保存 API Key（只显示一次）", data);
    }

    @Hidden   // 🆕
    @Operation(summary = "启用/禁用 API Key")
    @PostMapping("/{id}/toggle")
    public Map<String, Object> toggle(
            @Parameter(description = "Key ID")
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> req) {
        User user = requireLogin();
        Boolean enabled = req.getOrDefault("enabled", true);
        ApiKey key = apiKeyService.setEnabled(user.getId(), id, enabled);
        return ok("操作成功", Map.of("id", key.getId(), "enabled", key.getEnabled()));
    }

    @Hidden   // 🆕
    @Operation(summary = "重置 API Key")
    @PostMapping("/{id}/reset")
    public Map<String, Object> reset(
            @Parameter(description = "Key ID")
            @PathVariable Long id) {
        User user = requireLogin();
        ApiKey key = apiKeyService.resetKey(user.getId(), id);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", key.getId());
        data.put("apiKey", key.getApiKey());

        return ok("重置成功，请立即保存新 API Key（只显示一次）", data);
    }

    @Hidden   // 🆕
    @Operation(summary = "删除 API Key")
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(
            @Parameter(description = "Key ID")
            @PathVariable Long id) {
        User user = requireLogin();
        apiKeyService.deleteKey(user.getId(), id);
        return ok("删除成功", Map.of());
    }

    private String maskKey(String key) {
        if (key == null || key.length() < 12) return "***";
        return key.substring(0, 8) + "****" + key.substring(key.length() - 4);
    }

    private Map<String, Object> ok(String message, Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", message);
        r.put("data", data);
        return r;
    }
}