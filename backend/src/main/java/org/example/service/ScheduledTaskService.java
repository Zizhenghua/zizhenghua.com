package org.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.StockRealtime;
import org.example.model.SwIndexDaily;
import org.example.model.UserStock;
import org.example.repository.StockRealtimeRepository;
import org.example.repository.SwIndexDailyRepository;
import org.example.repository.UserStockRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 定时任务：市场观察推送 + 自选股监控推送
 *
 * ⚠️ 设计说明：
 *   - 不依赖 Controller，直接调 Repository
 *   - 原因：Service 层反向依赖 Controller 会破坏分层
 *   - 取数逻辑和 Controller 有少量重复，但职责不同（一个是 JSON API，一个是消息推送）
 */
@Service
public class ScheduledTaskService {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskService.class);

    @Value("${dingtalk.webhook:}")
    private String dingtalkWebhook;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserStockRepository userStockRepository;

    @Autowired
    private StockRealtimeRepository stockRealtimeRepository;

    @Autowired
    private SwIndexDailyRepository swIndexDailyRepository;

    // ===================== 1. 每日市场观察（15:40） =====================
    @Scheduled(cron = "0 40 15 * * MON-FRI")
    public void sendMarketSummary() {
        if (!isWebhookConfigured()) return;
        try {
            List<Map<String, Object>> volumeSpike = queryVolumeSpike();
            List<Map<String, Object>> amplitudeExtreme = queryAmplitudeExtreme();
            List<Map<String, Object>> sectorPerformance = querySectorPerformance();

            String message = buildMessage(volumeSpike, amplitudeExtreme, sectorPerformance);
            sendToDingtalk(message);
        } catch (Exception e) {
            log.error("[ScheduledTask] 推送市场观察失败: {}", e.getMessage(), e);
        }
    }

    // ===================== 2. 自选股监控（9:40） =====================
    @Scheduled(cron = "0 40 9 * * MON-FRI")
    public void sendWatchlistSummary() {
        if (!isWebhookConfigured()) return;
        try {
            List<Long> userIds = userStockRepository.findAllUserIds();
            if (userIds.isEmpty()) {
                log.info("[ScheduledTask] 暂无用户添加自选股");
                return;
            }

            for (Long userId : userIds) {
                List<UserStock> watchlist = userStockRepository.findByUserId(userId);
                if (watchlist.isEmpty()) continue;

                StringBuilder sb = new StringBuilder();
                sb.append("市场观察 📊 **自选股监控**\n\n");
                sb.append("用户ID: ").append(userId).append("\n\n");
                sb.append("| 代码 | 名称 | 最新价 | 涨跌幅 |\n");
                sb.append("|------|------|--------|--------|\n");

                for (UserStock stock : watchlist) {
                    String stockInfo = getStockRealtimeForMessage(stock.getStockCode(), stock.getStockName());
                    sb.append(stockInfo).append("\n");
                }

                sb.append("\n---\n*数据仅供观察，不构成投资建议*");

                sendToDingtalk(sb.toString());
            }
        } catch (Exception e) {
            log.error("[ScheduledTask] 推送自选股监控失败: {}", e.getMessage(), e);
        }
    }

    // ===================== dev 测试推送 =====================
    @PostConstruct
    @Profile("dev")
    public void testSend() {
        if (!isWebhookConfigured()) {
            log.info("[ScheduledTask] webhook 未配置，跳过 dev 测试推送");
            return;
        }
        new Thread(() -> {
            try {
                Thread.sleep(5000);
                sendMarketSummary();
                Thread.sleep(1000);
                sendWatchlistSummary();
            } catch (Exception e) {
                log.error("[ScheduledTask] dev 测试推送失败: {}", e.getMessage(), e);
            }
        }, "scheduled-task-test").start();
    }

    private boolean isWebhookConfigured() {
        if (dingtalkWebhook == null || dingtalkWebhook.trim().isEmpty()) {
            log.info("[ScheduledTask] webhook 未配置，跳过推送");
            return false;
        }
        return true;
    }

    // ============================================================
    // 取数逻辑（直接调 Repository，不经过 Controller）
    // ============================================================

    /**
     * 量比异动榜（原 MarketController.getVolumeSpike 逻辑）
     */
    private List<Map<String, Object>> queryVolumeSpike() {
        List<Object[]> rows = stockRealtimeRepository.findVolumeSpike();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("volumeRatio", row[4]);
            list.add(item);
        }
        return list;
    }

    /**
     * 振幅极端榜（原 MarketController.getAmplitudeExtreme 逻辑）
     */
    private List<Map<String, Object>> queryAmplitudeExtreme() {
        List<Object[]> rows = stockRealtimeRepository.findAmplitudeExtreme();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", row[0]);
            item.put("name", row[1]);
            item.put("latestPrice", row[2]);
            item.put("changePercent", row[3]);
            item.put("amplitude", row[4]);
            list.add(item);
        }
        return list;
    }

    /**
     * 行业涨跌幅（原 SectorController.getSectorPerformance 逻辑）
     */
    private List<Map<String, Object>> querySectorPerformance() {
        String latestDate = swIndexDailyRepository.findLatestDate();
        if (latestDate == null) return Collections.emptyList();

        List<SwIndexDaily> sectors = swIndexDailyRepository.findByDateOrderByChangePercentDesc(latestDate);
        List<Map<String, Object>> list = new ArrayList<>();
        for (SwIndexDaily s : sectors) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", s.getName());
            item.put("changePercent", s.getChangePercent());
            item.put("amount", s.getAmount());
            list.add(item);
        }
        return list;
    }

    /**
     * 单只股票实时行情（原 StockController.getRealtime 逻辑，取需要的字段）
     */
    private String getStockRealtimeForMessage(String code, String name) {
        try {
            Optional<StockRealtime> opt = stockRealtimeRepository.findById(code);
            if (opt.isEmpty()) {
                return "| " + code + " | " + name + " | -- | -- |";
            }
            StockRealtime s = opt.get();
            // 排除指数
            if (s.getName() != null && s.getName().contains("指数")) {
                return "| " + code + " | " + name + " | -- | -- |";
            }
            Double price = s.getLatestPrice();
            Double change = s.getChangePercent();
            String priceStr = price != null ? String.format("%.2f", price) : "--";
            String changeStr = change != null ? String.format("%.2f%%", change) : "--";
            return "| " + code + " | " + name + " | " + priceStr + " | " + changeStr + " |";
        } catch (Exception e) {
            log.warn("[ScheduledTask] 取 {} 实时行情失败: {}", code, e.getMessage());
            return "| " + code + " | " + name + " | 获取失败 | -- |";
        }
    }

    // ===================== 消息构建 =====================
    private String buildMessage(List<Map<String, Object>> volumeList,
                                List<Map<String, Object>> amplitudeList,
                                List<Map<String, Object>> sectorList) {
        StringBuilder sb = new StringBuilder();
        sb.append("市场观察 📊 **每日市场观察**\n\n");

        sb.append("📈 **量比异动榜**\n");
        if (volumeList == null || volumeList.isEmpty()) {
            sb.append("  无显著异动\n");
        } else {
            volumeList.stream().limit(5).forEach(item -> {
                sb.append("  ").append(item.get("code")).append(" ")
                        .append(item.get("name")).append(" | 量比 ")
                        .append(item.get("volumeRatio")).append(" | 涨幅 ")
                        .append(item.get("changePercent")).append("%\n");
            });
        }

        sb.append("\n🔍 **振幅极端榜**\n");
        if (amplitudeList == null || amplitudeList.isEmpty()) {
            sb.append("  无极端振幅\n");
        } else {
            amplitudeList.stream().limit(5).forEach(item -> {
                sb.append("  ").append(item.get("code")).append(" ")
                        .append(item.get("name")).append(" | 振幅 ")
                        .append(item.get("amplitude")).append("%\n");
            });
        }

        sb.append("\n🏭 **行业轮动**\n");
        if (sectorList == null || sectorList.isEmpty()) {
            sb.append("  无行业数据\n");
        } else {
            sb.append("  📈 领涨：");
            sectorList.stream().limit(3).forEach(item -> {
                sb.append(item.get("name")).append("(").append(item.get("changePercent")).append("%) ");
            });
            sb.append("\n  📉 领跌：");
            int size = sectorList.size();
            for (int i = Math.max(0, size - 3); i < size; i++) {
                Map<String, Object> item = sectorList.get(i);
                sb.append(item.get("name")).append("(").append(item.get("changePercent")).append("%) ");
            }
        }

        sb.append("\n\n---\n*数据仅供观察，不构成投资建议*");
        return sb.toString();
    }

    // ===================== 钉钉推送 =====================
    private void sendToDingtalk(String message) throws Exception {
        if (dingtalkWebhook == null || dingtalkWebhook.trim().isEmpty()) {
            log.info("[ScheduledTask] webhook 未配置，跳过推送");
            return;
        }

        Map<String, Object> payload = Map.of(
                "msgtype", "text",
                "text", Map.of("content", message)
        );
        String json = objectMapper.writeValueAsString(payload);

        URL url = new URL(dingtalkWebhook);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        conn.getOutputStream().flush();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.debug("[ScheduledTask] 钉钉响应: {}", line);
            }
        } finally {
            conn.disconnect();
        }
    }
}
