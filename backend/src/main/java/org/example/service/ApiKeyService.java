package org.example.service;

import org.example.model.ApiKey;
import org.example.repository.ApiKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * API Key 管理
 */
@Service
public class ApiKeyService {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyService.class);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 每个用户最多创建的 Key 数量 */
    private static final int MAX_KEYS_PER_USER = 5;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Transactional
    public ApiKey generateKey(Long userId, String name) {
        long count = apiKeyRepository.countByUserId(userId);
        if (count >= MAX_KEYS_PER_USER) {
            throw new IllegalArgumentException("每个用户最多创建 " + MAX_KEYS_PER_USER + " 个 API Key");
        }

        ApiKey key = new ApiKey();
        key.setUserId(userId);
        key.setApiKey(generateRandomKey());
        key.setName(name != null && !name.trim().isEmpty() ? name.trim() : "默认 Key");
        key.setDailyLimit(1000);
        key.setMonthlyLimit(10000);
        key.setEnabled(true);
        key.setCreatedAt(LocalDateTime.now());

        apiKeyRepository.save(key);
        log.info("[ApiKey] 用户 {} 创建 API Key: {}", userId, maskKey(key.getApiKey()));
        return key;
    }

    @Transactional
    public ApiKey generateDefaultKey(Long userId) {
        return generateKey(userId, "默认 Key");
    }

    public List<ApiKey> listByUser(Long userId) {
        return apiKeyRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<ApiKey> findByApiKey(String apiKey) {
        return apiKeyRepository.findByApiKey(apiKey);
    }

    /**
     * 🆕 按 ID 查询 Key，并检查归属
     */
    public ApiKey getByIdAndUser(Long userId, Long keyId) {
        ApiKey key = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new IllegalArgumentException("API Key 不存在"));
        if (!key.getUserId().equals(userId)) {
            throw new IllegalArgumentException("无权操作此 API Key");
        }
        return key;
    }

    @Transactional
    public ApiKey setEnabled(Long userId, Long keyId, boolean enabled) {
        ApiKey key = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new IllegalArgumentException("API Key 不存在"));
        if (!key.getUserId().equals(userId)) {
            throw new IllegalArgumentException("无权操作此 API Key");
        }
        key.setEnabled(enabled);
        apiKeyRepository.save(key);
        return key;
    }

    @Transactional
    public ApiKey resetKey(Long userId, Long keyId) {
        ApiKey key = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new IllegalArgumentException("API Key 不存在"));
        if (!key.getUserId().equals(userId)) {
            throw new IllegalArgumentException("无权操作此 API Key");
        }
        key.setApiKey(generateRandomKey());
        key.setLastUsedAt(null);
        apiKeyRepository.save(key);
        log.info("[ApiKey] 用户 {} 重置 API Key: {}", userId, maskKey(key.getApiKey()));
        return key;
    }

    @Transactional
    public void deleteKey(Long userId, Long keyId) {
        ApiKey key = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new IllegalArgumentException("API Key 不存在"));
        if (!key.getUserId().equals(userId)) {
            throw new IllegalArgumentException("无权操作此 API Key");
        }
        apiKeyRepository.delete(key);
        log.info("[ApiKey] 用户 {} 删除 API Key: {}", userId, keyId);
    }

    @Transactional
    public void deleteAllByUser(Long userId) {
        apiKeyRepository.deleteByUserId(userId);
    }

    @Transactional
    public void updateLastUsedAt(String apiKey) {
        apiKeyRepository.updateLastUsedAt(apiKey);
    }

    private String generateRandomKey() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String maskKey(String key) {
        if (key == null || key.length() < 12) return "***";
        return key.substring(0, 8) + "****" + key.substring(key.length() - 4);
    }
}