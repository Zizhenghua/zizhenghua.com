package org.example.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.BacktestHistory;
import org.example.model.User;
import org.example.repository.BacktestHistoryRepository;
import org.example.util.CurrentUserUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BacktestHistoryControllerTest {

    @Mock private BacktestHistoryRepository repository;
    @Mock private CurrentUserUtil currentUserUtil;

    @InjectMocks private BacktestHistoryController controller;

    // 真实的 ObjectMapper（不是 mock，因为我们想验证真实序列化）
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws Exception {
        // 用反射把真实 objectMapper 注入 controller（@InjectMocks 不会自动注入 final 字段）
        var field = BacktestHistoryController.class.getDeclaredField("objectMapper");
        field.setAccessible(true);
        field.set(controller, objectMapper);
    }

    private User mockUser(Long id) {
        User u = new User();
        u.setId(id);
        u.setPhone("13800138000");
        return u;
    }

    // ============================================================
    // 保存
    // ============================================================

    @Test
    @DisplayName("保存成功")
    void testSaveSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        // 模拟 save 时给 id 赋值
        doAnswer(invocation -> {
            BacktestHistory h = invocation.getArgument(0);
            h.setId(100L);
            return null;
        }).when(repository).save(any(BacktestHistory.class));

        Map<String, Object> req = Map.of(
                "name", "我的回测",
                "params", Map.of("codes", List.of("600519")),
                "result", Map.of("strategyReturn", 15.5)
        );

        Map<String, Object> result = controller.save(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals("保存成功", result.get("message"));
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals(100L, data.get("id"));
        verify(repository, times(1)).save(any(BacktestHistory.class));
    }

    @Test
    @DisplayName("保存失败：缺少 params")
    void testSaveMissingParams() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, Object> req = Map.of("name", "test");

        Map<String, Object> result = controller.save(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("缺少 params", result.get("message"));
        verify(repository, never()).save(any(BacktestHistory.class));
    }

    @Test
    @DisplayName("保存失败：未登录")
    void testSaveNotLoggedIn() {
        when(currentUserUtil.getCurrentUser()).thenReturn(null);

        Map<String, Object> req = Map.of("params", Map.of());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> controller.save(req));
        assertEquals("请先登录", ex.getMessage());
    }

    // ============================================================
    // 列表
    // ============================================================

    @Test
    @DisplayName("列表成功")
    @SuppressWarnings("unchecked")
    void testListSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        BacktestHistory h1 = new BacktestHistory();
        h1.setId(1L);
        h1.setUserId(1L);
        h1.setName("回测1");
        h1.setParams("{}");
        h1.setCreatedAt(LocalDateTime.now());

        // 🆕 分页版本
        when(repository.findByUserIdOrderByCreatedAtDesc(eq(1L), any(Pageable.class)))
                .thenReturn(List.of(h1));
        when(repository.countByUserId(1L)).thenReturn(1L);

        // 🆕 list 现在有两个参数
        Map<String, Object> result = controller.list(1, 20);

        assertTrue((Boolean) result.get("success"));

        // 🆕 返回结构变了：data 是 { items, total, page, size, totalPages }
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(1, items.size());
        assertEquals("回测1", items.get(0).get("name"));
        assertEquals(1L, data.get("total"));
        assertEquals(1, data.get("page"));
        assertEquals(20, data.get("size"));
    }

    @Test
    @DisplayName("列表：未登录")
    void testListNotLoggedIn() {
        when(currentUserUtil.getCurrentUser()).thenReturn(null);

        // 🆕 加参数
        assertThrows(RuntimeException.class, () -> controller.list(1, 20));
    }

    // ============================================================
    // 详情
    // ============================================================

    @Test
    @DisplayName("详情成功")
    @SuppressWarnings("unchecked")
    void testDetailSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        BacktestHistory h = new BacktestHistory();
        h.setId(10L);
        h.setUserId(1L);   // 属于当前用户
        h.setName("回测1");
        h.setParams("{\"codes\":[\"600519\"]}");
        h.setResult("{\"strategyReturn\":15.5}");
        h.setCreatedAt(LocalDateTime.now());

        when(repository.findById(10L)).thenReturn(Optional.of(h));

        Map<String, Object> result = controller.detail(10L);

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("回测1", data.get("name"));
        assertNotNull(data.get("params"));
    }

    @Test
    @DisplayName("详情失败：记录不存在")
    void testDetailNotFound() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);
        when(repository.findById(999L)).thenReturn(Optional.empty());

        Map<String, Object> result = controller.detail(999L);

        assertFalse((Boolean) result.get("success"));
        assertEquals("记录不存在", result.get("message"));
    }

    @Test
    @DisplayName("详情失败：越权（用户 A 看用户 B 的记录）")
    void testDetailOtherUser() {
        User user = mockUser(1L);   // 当前用户 A (id=1)
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        BacktestHistory h = new BacktestHistory();
        h.setId(10L);
        h.setUserId(2L);   // 属于用户 B (id=2)
        h.setName("B 的回测");

        when(repository.findById(10L)).thenReturn(Optional.of(h));

        Map<String, Object> result = controller.detail(10L);

        assertFalse((Boolean) result.get("success"));
        assertEquals("记录不存在", result.get("message"));
        // 关键：不应该返回 B 的数据
        assertNull(result.get("data"));
    }

    // ============================================================
    // 删除
    // ============================================================

    @Test
    @DisplayName("删除成功")
    void testDeleteSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        BacktestHistory h = new BacktestHistory();
        h.setId(10L);
        h.setUserId(1L);

        when(repository.findById(10L)).thenReturn(Optional.of(h));

        Map<String, Object> result = controller.delete(10L);

        assertTrue((Boolean) result.get("success"));
        assertEquals("删除成功", result.get("message"));
        verify(repository, times(1)).deleteById(10L);
    }

    @Test
    @DisplayName("删除失败：越权（用户 A 删用户 B 的记录）")
    void testDeleteOtherUser() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        BacktestHistory h = new BacktestHistory();
        h.setId(10L);
        h.setUserId(2L);   // 属于 B

        when(repository.findById(10L)).thenReturn(Optional.of(h));

        Map<String, Object> result = controller.delete(10L);

        assertFalse((Boolean) result.get("success"));
        assertEquals("记录不存在", result.get("message"));
        // 关键：不能删 B 的记录
        verify(repository, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("删除失败：记录不存在")
    void testDeleteNotFound() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);
        when(repository.findById(999L)).thenReturn(Optional.empty());

        Map<String, Object> result = controller.delete(999L);

        assertFalse((Boolean) result.get("success"));
        verify(repository, never()).deleteById(anyLong());
    }
}