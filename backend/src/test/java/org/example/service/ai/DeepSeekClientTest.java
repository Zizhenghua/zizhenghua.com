package org.example.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DeepSeekClient 单元测试
 *
 * 只测「未配置 API Key 时抛异常」和「isConfigured」，
 * 不测真实 HTTP 调用（需要 mock server）。
 */
class DeepSeekClientTest {

    private DeepSeekClient client;

    @BeforeEach
    void setUp() throws Exception {
        client = new DeepSeekClient(RestClient.builder(), new ObjectMapper());

        // 用反射把 apiKey 设为空
        var field = DeepSeekClient.class.getDeclaredField("apiKey");
        field.setAccessible(true);
        field.set(client, "");
    }

    @Test
    @DisplayName("未配置 API Key：isConfigured 返回 false")
    void testNotConfigured() {
        assertFalse(client.isConfigured());
    }

    @Test
    @DisplayName("未配置 API Key：chat 抛异常")
    void testChatWithoutApiKey() {
        assertThrows(IllegalStateException.class, () ->
                client.chat(List.of(Map.of("role", "user", "content", "hi")))
        );
    }
}