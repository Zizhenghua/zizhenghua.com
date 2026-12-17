package org.example.controller;

import org.example.config.ApiKeyAuthFilter;
import org.example.service.AiUsageService;
import org.example.service.ai.CodeGeneratorService;
import org.example.service.ai.DeepSeekClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiControllerTest {

    @Mock private CodeGeneratorService codeGeneratorService;
    @Mock private DeepSeekClient deepSeekClient;
    @Mock private AiUsageService aiUsageService;

    @InjectMocks private AiController aiController;

    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();

        ReflectionTestUtils.setField(aiController, "anonLimit", 30);
        ReflectionTestUtils.setField(aiController, "registeredLimit", 100);

        when(deepSeekClient.isConfigured()).thenReturn(true);
    }

    // ============================================================
    // 参数校验
    // ============================================================

    @Test
    @DisplayName("prompt 为空：返回失败")
    void testEmptyPrompt() {
        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", ""), request);

        assertFalse((Boolean) result.get("success"));
        assertEquals("prompt 不能为空", result.get("message"));
        verify(codeGeneratorService, never()).generate(anyString(), anyString());
    }

    @Test
    @DisplayName("prompt 太长：返回失败")
    void testPromptTooLong() {
        String longPrompt = "a".repeat(2001);
        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", longPrompt), request);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("2000"));
    }

    @Test
    @DisplayName("language 不支持：返回失败")
    void testInvalidLanguage() {
        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test", "language", "ruby"), request);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("python"));
    }

    @Test
    @DisplayName("DeepSeek 未配置：返回失败")
    void testDeepSeekNotConfigured() {
        when(deepSeekClient.isConfigured()).thenReturn(false);

        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test"), request);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("未配置"));
    }

    // ============================================================
    // 匿名限流
    // ============================================================

    @Test
    @DisplayName("匿名用户：额度用完返回失败")
    void testAnonymousLimitExceeded() {
        request.setRemoteAddr("1.1.1.1");
        when(aiUsageService.getTodayUsage(anyString())).thenReturn(30L);

        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test"), request);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("30/30"));
        assertTrue(((String) result.get("message")).contains("注册"));
    }

    @Test
    @DisplayName("匿名用户：额度未用完，正常生成")
    @SuppressWarnings("unchecked")
    void testAnonymousSuccess() {
        request.setRemoteAddr("1.1.1.1");
        when(aiUsageService.getTodayUsage(anyString())).thenReturn(10L);
        when(codeGeneratorService.generate(anyString(), anyString()))
                .thenReturn("```python\nprint('hello')\n```");

        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test"), request);

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("python", data.get("language"));
        assertNotNull(data.get("raw"));
        // remaining = 30 - 10 - 1 = 19，是 Long 类型
        assertEquals(19L, data.get("remaining"));
        verify(aiUsageService, times(1)).increment(anyString());
    }

    // ============================================================
    // JWT 用户
    // ============================================================

    @Test
    @DisplayName("JWT 用户：使用 registeredLimit")
    void testJwtUserLimit() {
        request.setAttribute(ApiKeyAuthFilter.ATTR_AUTH_TYPE, ApiKeyAuthFilter.AUTH_TYPE_JWT);
        org.example.model.User u = new org.example.model.User();
        u.setId(42L);
        request.setAttribute(ApiKeyAuthFilter.ATTR_CURRENT_USER, u);

        when(aiUsageService.getTodayUsage("user:42")).thenReturn(100L);

        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test"), request);

        assertFalse((Boolean) result.get("success"));
        assertTrue(((String) result.get("message")).contains("100/100"));
    }

    // ============================================================
    // API Key 用户
    // ============================================================

    @Test
    @DisplayName("API Key 用户：使用 registeredLimit")
    void testApiKeyUserLimit() {
        request.setAttribute(ApiKeyAuthFilter.ATTR_AUTH_TYPE, ApiKeyAuthFilter.AUTH_TYPE_API_KEY);
        request.setAttribute(ApiKeyAuthFilter.ATTR_API_KEY_ID, 999L);

        when(aiUsageService.getTodayUsage("key:999")).thenReturn(100L);

        Map<String, Object> result = aiController.generateCode(
                Map.of("prompt", "test"), request);

        assertFalse((Boolean) result.get("success"));
    }

    // ============================================================
    // health
    // ============================================================

    @Test
    @DisplayName("health：返回 configured")
    @SuppressWarnings("unchecked")
    void testHealth() {
        Map<String, Object> result = aiController.health();

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals(true, data.get("configured"));
    }
}