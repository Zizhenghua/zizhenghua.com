package org.example.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * AI 接口每日用量统计
 *
 * Redis key 设计：
 *   ai:usage:{identity}:{yyyy-MM-dd}  → 次数，2 天过期
 *
 * identity:
 *   - 匿名：ip
 *   - 注册：userId
 *   - API Key：apiKey
 */
@Service
public class AiUsageService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String PREFIX = "ai:usage:";

    @Autowired
    private StringRedisTemplate redisTemplate;

    public long increment(String identity) {
        if (identity == null || identity.isEmpty()) return 0;
        String key = buildKey(identity);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, Duration.ofDays(2));
        }
        return count == null ? 0 : count;
    }

    public long getTodayUsage(String identity) {
        if (identity == null || identity.isEmpty()) return 0;
        String v = redisTemplate.opsForValue().get(buildKey(identity));
        return parseLong(v);
    }

    private String buildKey(String identity) {
        return PREFIX + identity + ":" + LocalDate.now().format(DATE_FMT);
    }

    private long parseLong(String v) {
        if (v == null || v.isEmpty()) return 0;
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}