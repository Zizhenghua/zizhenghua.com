package org.example.service;

import org.example.model.ApiKey;              // 🆕
import org.example.model.User;
import org.example.repository.ApiKeyRepository;
import org.example.repository.BacktestHistoryRepository;
import org.example.repository.UserRepository;
import org.example.repository.UserStockRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * 管理后台
 */
@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private UserStockRepository userStockRepository;

    @Autowired
    private BacktestHistoryRepository backtestHistoryRepository;

    /** 🆕 用量统计 */
    @Autowired
    private ApiUsageService apiUsageService;

    public Map<String, Object> listUsers(int page, int size, String keyword) {
        if (page < 1) page = 1;
        if (size < 1 || size > 100) size = 20;

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<User> pageResult;
        if (keyword != null && !keyword.trim().isEmpty()) {
            pageResult = userRepository.searchByKeyword(keyword.trim(), pageable);
        } else {
            pageResult = userRepository.findAll(pageable);
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (User u : pageResult.getContent()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("phone", u.getPhone());
            m.put("nickname", u.getNickname());
            m.put("role", u.getRole());
            m.put("status", u.getStatus());
            m.put("createdAt", u.getCreatedAt() != null ? u.getCreatedAt().toString() : null);
            m.put("lastLoginAt", u.getLastLoginAt() != null ? u.getLastLoginAt().toString() : null);
            m.put("lockedUntil", u.getLockedUntil() != null ? u.getLockedUntil().toString() : null);
            items.add(m);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", pageResult.getTotalElements());
        result.put("page", page);
        result.put("size", size);
        result.put("totalPages", pageResult.getTotalPages());
        return result;
    }

    @Transactional
    public void disableUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (user.isAdmin()) {
            throw new IllegalArgumentException("不能禁用管理员");
        }
        user.setStatus("DISABLED");
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);
        log.info("[Admin] 禁用用户: {}", userId);
    }

    @Transactional
    public void enableUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        user.setStatus("ACTIVE");
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);
        log.info("[Admin] 启用用户: {}", userId);
    }

    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (user.isAdmin()) {
            throw new IllegalArgumentException("不能删除管理员");
        }
        apiKeyRepository.deleteByUserId(userId);
        userStockRepository.deleteByUserId(userId);
        backtestHistoryRepository.deleteByUserId(userId);
        userRepository.delete(user);
        log.info("[Admin] 删除用户: {}", userId);
    }

    public Map<String, Object> getStats() {
        Map<String, Object> result = new LinkedHashMap<>();

        long totalUsers = userRepository.count();
        result.put("totalUsers", totalUsers);

        LocalDateTime todayStart = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);
        long todayNewUsers = userRepository.countByCreatedAtAfter(todayStart);
        result.put("todayNewUsers", todayNewUsers);

        long activeUsers = userRepository.countByStatus("ACTIVE");
        result.put("activeUsers", activeUsers);

        long disabledUsers = userRepository.countByStatus("DISABLED");
        result.put("disabledUsers", disabledUsers);

        return result;
    }

    /**
     * 🆕 查询指定用户的所有 API Key 用量
     */
    public List<Map<String, Object>> getUserUsage(Long userId) {
        List<ApiKey> keys = apiKeyRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<Map<String, Object>> result = new ArrayList<>();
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
            m.put("lastUsedAt", k.getLastUsedAt() != null ? k.getLastUsedAt().toString() : null);
            result.add(m);
        }
        return result;
    }

    /**
     * 🆕 API Key 脱敏
     */
    private String maskKey(String key) {
        if (key == null || key.length() < 12) return "***";
        return key.substring(0, 8) + "****" + key.substring(key.length() - 4);
    }
}