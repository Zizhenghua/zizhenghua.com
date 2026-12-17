package org.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 服务器告警推送服务
 *
 * 规则：
 *   - 所有告警消息必须以【告警】开头（钉钉机器人关键词过滤需要）
 *   - 只推"服务器异常"级别的告警，不推业务通知
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    @Value("${dingtalk.webhook:}")
    private String webhook;

    @Autowired
    private ObjectMapper objectMapper;

    /** 防止告警风暴：同一秒内只推一条 */
    private volatile long lastAlertTime = 0;
    private static final long ALERT_COOLDOWN_MS = 5_000L;

    @PostConstruct
    public void checkConfig() {
        if (webhook == null || webhook.trim().isEmpty()) {
            log.warn("[Alert] 钉钉 Webhook 未配置，服务器告警将不会推送");
        } else {
            log.info("[Alert] 钉钉 Webhook 已配置，服务器告警将推送");
        }
    }

    /**
     * 推送服务器异常告警
     *
     * @param exception 异常
     */
    public void alertServerError(Throwable exception) {
        if (webhook == null || webhook.trim().isEmpty()) return;

        // 冷却：5 秒内只推一条，防止告警风暴
        long now = System.currentTimeMillis();
        if (now - lastAlertTime < ALERT_COOLDOWN_MS) {
            log.debug("[Alert] 冷却中，跳过本次告警");
            return;
        }
        lastAlertTime = now;

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String errorMsg = exception == null ? "未知异常" :
                exception.getClass().getSimpleName() + ": " +
                        (exception.getMessage() == null ? "(无消息)" : exception.getMessage());

        // ⚠️ 必须含"告警"关键词（钉钉机器人关键词过滤）
        String message = String.format(
                "【告警】服务器异常\n" +
                        "时间：%s\n" +
                        "异常：%s",
                time, errorMsg
        );

        sendToDingtalk(message);
    }

    /**
     * 推送启动成功通知（可选，不推也行）
     */
    public void alertServerStarted() {
        if (webhook == null || webhook.trim().isEmpty()) return;

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String message = String.format("【告警】服务器已启动\n时间：%s", time);
        sendToDingtalk(message);
    }

    /**
     * 底层推送方法
     */
    private void sendToDingtalk(String message) {
        try {
            Map<String, Object> payload = Map.of(
                    "msgtype", "text",
                    "text", Map.of("content", message)
            );
            String json = objectMapper.writeValueAsString(payload);

            URL url = new URL(webhook);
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
                    log.info("[Alert] 钉钉响应: {}", line);
                }
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            log.error("[Alert] 推送钉钉告警失败: {}", e.getMessage(), e);
        }
    }
}