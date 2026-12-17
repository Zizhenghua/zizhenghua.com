package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.exception.UnauthorizedException;
import org.example.model.User;
import org.example.service.AdminService;
import org.example.util.CurrentUserUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Hidden   // 🆕 从 Swagger 文档隐藏
@Tag(name = "管理后台", description = "管理员接口（仅 ADMIN 可访问）")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @Autowired
    private AdminService adminService;

    @Autowired
    private CurrentUserUtil currentUserUtil;

    private User requireAdmin() {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            throw new UnauthorizedException();
        }
        if (!user.isAdmin()) {
            throw new IllegalArgumentException("无权限，仅管理员可访问");
        }
        return user;
    }

    @Operation(summary = "用户列表")
    @GetMapping("/users")
    public Map<String, Object> listUsers(
            @Parameter(description = "页码（从 1 开始）")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量（1-100）")
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "搜索关键词（手机号或昵称）")
            @RequestParam(required = false) String keyword) {
        requireAdmin();
        Map<String, Object> data = adminService.listUsers(page, size, keyword);
        return ok("ok", data);
    }

    @Operation(summary = "禁用用户")
    @PostMapping("/users/{id}/disable")
    public Map<String, Object> disableUser(
            @Parameter(description = "用户 ID")
            @PathVariable Long id) {
        requireAdmin();
        adminService.disableUser(id);
        return ok("已禁用", Map.of());
    }

    @Operation(summary = "启用用户")
    @PostMapping("/users/{id}/enable")
    public Map<String, Object> enableUser(
            @Parameter(description = "用户 ID")
            @PathVariable Long id) {
        requireAdmin();
        adminService.enableUser(id);
        return ok("已启用", Map.of());
    }

    @Operation(summary = "删除用户（连带数据）")
    @DeleteMapping("/users/{id}")
    public Map<String, Object> deleteUser(
            @Parameter(description = "用户 ID")
            @PathVariable Long id) {
        User admin = requireAdmin();
        if (admin.getId().equals(id)) {
            throw new IllegalArgumentException("不能删除自己");
        }
        adminService.deleteUser(id);
        return ok("已删除", Map.of());
    }

    @Operation(summary = "统计信息")
    @GetMapping("/stats")
    public Map<String, Object> getStats() {
        requireAdmin();
        Map<String, Object> data = adminService.getStats();
        return ok("ok", data);
    }

    /**
     * 查询指定用户的 API Key 用量
     */
    @Operation(summary = "查询指定用户的 API Key 用量")
    @GetMapping("/users/{id}/usage")
    public Map<String, Object> getUserUsage(
            @Parameter(description = "用户 ID")
            @PathVariable Long id) {
        requireAdmin();
        return ok("ok", adminService.getUserUsage(id));
    }

    private Map<String, Object> ok(String message, Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", message);
        r.put("data", data);
        return r;
    }
}