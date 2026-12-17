package org.example.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * API 用量统计
 *
 * Redis key 设计：
 *   日计数：api:usage:{apiKey}:{yyyy-MM-dd}     → 次数，60 天过期
 *   月计数：api:usage:month:{apiKey}:{yyyy-MM}  → 次数，60 天过期
 *
 * 改动历史：
 *   - 旧实现 getMonthUsage 用 KEYS 命令扫所有日 key，O(N) 阻塞 Redis，已废弃
 *   - 新实现 increment 时同时累加日、月两个计数器，getMonthUsage 直接 GET，O(1)
 *   - 兼容性：旧数据（只有日 key 没有月 key）的月份用量会显示为 0
 */
@Service
public class ApiUsageService {

    private static final Logger log = LoggerFactory.getLogger(ApiUsageService.class);

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    /** 保留天数 */
    private static final int KEEP_DAYS = 60;

    /** 日 key 前缀 */
    private static final String DAY_PREFIX = "api:usage:";

    /** 月 key 前缀 */
    private static final String MONTH_PREFIX = "api:usage:month:";

    @Autowired
    private StringRedisTemplate redisTemplate;

    /**
     * 记录一次调用（自增）
     *
     * 同时累加：
     *   - 日计数器（用于 getTodayUsage / getDailyUsage）
     *   - 月计数器（用于 getMonthUsage）
     *
     * @return 今日累计次数
     */
    public long increment(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) return 0;

        LocalDate today = LocalDate.now();

        // 1. 日计数
        String dayKey = buildDayKey(apiKey, today);
        Long dayCount = redisTemplate.opsForValue().increment(dayKey);
        if (dayCount != null && dayCount == 1) {
            redisTemplate.expire(dayKey, Duration.ofDays(KEEP_DAYS));
        }

        // 2. 月计数（同期累加，用于 getMonthUsage O(1) 查询）
        String monthKey = buildMonthKey(apiKey, today);
        Long monthCount = redisTemplate.opsForValue().increment(monthKey);
        if (monthCount != null && monthCount == 1) {
            redisTemplate.expire(monthKey, Duration.ofDays(KEEP_DAYS));
        }

        return dayCount == null ? 0 : dayCount;
    }

    /**
     * 查询今日用量
     */
    public long getTodayUsage(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) return 0;
        String v = redisTemplate.opsForValue().get(buildDayKey(apiKey, LocalDate.now()));
        return parseLong(v);
    }

    /**
     * 查询本月用量
     *
     * 已从 KEYS 扫描改为直接 GET 月计数器：
     *   - 旧实现：KEYS api:usage:{apiKey}:2026-09-*    → O(N) 阻塞
     *   - 新实现：GET  api:usage:month:{apiKey}:2026-09 → O(1)
     *
     * 兼容性说明：
     *   - 新计数从本次部署开始累加
     *   - 当月已产生的旧数据（只有日 key）不会计入，会显示为「从部署日起的本月用量」
     */
    public long getMonthUsage(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) return 0;
        String v = redisTemplate.opsForValue().get(buildMonthKey(apiKey, LocalDate.now()));
        return parseLong(v);
    }

    /**
     * 查询最近 N 天的每日用量
     */
    public List<Map<String, Object>> getDailyUsage(String apiKey, int days) {
        List<Map<String, Object>> result = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            String v = redisTemplate.opsForValue().get(buildDayKey(apiKey, d));
            Map<String, Object> item = new TreeMap<>();
            item.put("date", d.toString());
            item.put("count", parseLong(v));
            result.add(item);
        }
        return result;
    }

    /**
     * 构造日 key：api:usage:{apiKey}:{yyyy-MM-dd}
     */
    private String buildDayKey(String apiKey, LocalDate date) {
        return DAY_PREFIX + apiKey + ":" + date.format(DATE_FMT);
    }

    /**
     * 构造月 key：api:usage:month:{apiKey}:{yyyy-MM}
     */
    private String buildMonthKey(String apiKey, LocalDate date) {
        return MONTH_PREFIX + apiKey + ":" + date.format(MONTH_FMT);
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