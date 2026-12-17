package org.example.controller;

import org.example.model.User;
import org.example.model.UserStock;
import org.example.repository.UserStockRepository;
import org.example.util.CurrentUserUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserStockControllerTest {

    @Mock private UserStockRepository userStockRepository;
    @Mock private CurrentUserUtil currentUserUtil;

    @InjectMocks private UserStockController controller;

    private User mockUser(Long id) {
        User u = new User();
        u.setId(id);
        u.setPhone("13800138000");
        return u;
    }

    // ============================================================
    // 添加自选
    // ============================================================

    @Test
    @DisplayName("添加自选成功")
    void testAddStockSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);
        when(userStockRepository.findByUserIdAndStockCode(1L, "600519")).thenReturn(Optional.empty());

        Map<String, Object> req = Map.of("stockCode", "600519", "stockName", "贵州茅台");
        Map<String, Object> result = controller.addStock(req);

        assertTrue((Boolean) result.get("success"));
        assertEquals("添加自选股成功", result.get("message"));
        verify(userStockRepository, times(1)).save(any(UserStock.class));
    }

    @Test
    @DisplayName("添加自选失败：重复添加")
    void testAddStockDuplicate() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        UserStock existing = new UserStock();
        existing.setUserId(1L);
        existing.setStockCode("600519");
        when(userStockRepository.findByUserIdAndStockCode(1L, "600519"))
                .thenReturn(Optional.of(existing));

        Map<String, Object> req = Map.of("stockCode", "600519");
        Map<String, Object> result = controller.addStock(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("该股票已在自选列表中", result.get("message"));
        verify(userStockRepository, never()).save(any(UserStock.class));
    }

    @Test
    @DisplayName("添加自选失败：未登录")
    void testAddStockNotLoggedIn() {
        when(currentUserUtil.getCurrentUser()).thenReturn(null);

        Map<String, Object> req = Map.of("stockCode", "600519");

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> controller.addStock(req));
        assertEquals("请先登录", ex.getMessage());
    }

    @Test
    @DisplayName("添加自选失败：缺少 stockCode")
    void testAddStockMissingCode() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, Object> req = Map.of("stockName", "贵州茅台");
        Map<String, Object> result = controller.addStock(req);

        assertFalse((Boolean) result.get("success"));
        assertEquals("stockCode 不能为空", result.get("message"));
    }

    // ============================================================
    // 删除自选
    // ============================================================

    @Test
    @DisplayName("删除自选成功")
    void testRemoveStockSuccess() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        Map<String, Object> result = controller.removeStock("600519");

        assertTrue((Boolean) result.get("success"));
        verify(userStockRepository, times(1)).deleteByUserIdAndStockCode(1L, "600519");
    }

    @Test
    @DisplayName("删除自选：只能删自己的（用户 A 不能删用户 B 的）")
    void testRemoveStockOnlyOwn() {
        // 用户 A 登录（id=1）
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        // 前端请求删 600519 —— 后端只会传当前用户 id=1
        // 所以即使 600519 属于用户 2，也不影响
        controller.removeStock("600519");

        // 验证调用时用的是 id=1，不是别人
        verify(userStockRepository, times(1))
                .deleteByUserIdAndStockCode(eq(1L), eq("600519"));
        verify(userStockRepository, never())
                .deleteByUserIdAndStockCode(eq(2L), anyString());
    }

    // ============================================================
    // 查询列表
    // ============================================================

    @Test
    @DisplayName("查询自选列表")
    @SuppressWarnings("unchecked")
    void testListStocks() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);

        UserStock s1 = new UserStock();
        s1.setUserId(1L);
        s1.setStockCode("600519");
        s1.setStockName("贵州茅台");

        when(userStockRepository.findByUserId(1L)).thenReturn(Collections.singletonList(s1));

        Map<String, Object> result = controller.listStocks();

        assertTrue((Boolean) result.get("success"));
        List<UserStock> data = (List<UserStock>) result.get("data");
        assertEquals(1, data.size());
        assertEquals("600519", data.get(0).getStockCode());
    }

    // ============================================================
    // 检查
    // ============================================================

    @Test
    @DisplayName("检查存在")
    @SuppressWarnings("unchecked")
    void testCheckStockExists() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);
        when(userStockRepository.findByUserIdAndStockCode(1L, "600519"))
                .thenReturn(Optional.of(new UserStock()));

        Map<String, Object> result = controller.checkStock("600519");

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals(true, data.get("exists"));
    }

    @Test
    @DisplayName("检查不存在")
    @SuppressWarnings("unchecked")
    void testCheckStockNotExists() {
        User user = mockUser(1L);
        when(currentUserUtil.getCurrentUser()).thenReturn(user);
        when(userStockRepository.findByUserIdAndStockCode(1L, "999999"))
                .thenReturn(Optional.empty());

        Map<String, Object> result = controller.checkStock("999999");

        assertTrue((Boolean) result.get("success"));
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals(false, data.get("exists"));
    }
}