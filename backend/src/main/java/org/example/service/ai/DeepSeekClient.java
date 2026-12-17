package org.example.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * DeepSeek API 客户端
 *
 * 文档：https://api-docs.deepseek.com/
 */
@Component
public class DeepSeekClient {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekClient.class);

    @Value("${deepseek.api-key:}")
    private String apiKey;

    @Value("${deepseek.base-url:https://api.deepseek.com}")
    private String baseUrl;

    @Value("${deepseek.model:deepseek-chat}")
    private String model;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public DeepSeekClient(RestClient.Builder builder, ObjectMapper objectMapper) {
        this.restClient = builder.build();
        this.objectMapper = objectMapper;
    }

    /**
     * 对话（非流式）
     *
     * @param messages 消息列表，每个消息是 {role, content}
     * @return DeepSeek 回复的文本
     */
    public String chat(List<Map<String, String>> messages) {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new IllegalStateException("DeepSeek API Key 未配置");
        }

        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("model", model);
        ArrayNode msgArray = payload.putArray("messages");
        for (Map<String, String> msg : messages) {
            ObjectNode m = msgArray.addObject();
            m.put("role", msg.get("role"));
            m.put("content", msg.get("content"));
        }
        payload.put("stream", false);
        payload.put("temperature", 0.3);

        try {
            String body = restClient.post()
                    .uri(baseUrl + "/v1/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload.toString())
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(body);
            return root.path("choices").path(0).path("message").path("content").asText();
        } catch (Exception e) {
            log.error("[DeepSeek] 调用失败: {}", e.getMessage(), e);
            throw new RuntimeException("DeepSeek 调用失败: " + e.getMessage(), e);
        }
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isEmpty();
    }
}