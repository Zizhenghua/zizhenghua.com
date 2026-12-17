package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.exception.UnauthorizedException;
import org.example.model.User;
import org.example.model.UserStock;
import org.example.repository.UserStockRepository;
import org.example.util.CurrentUserUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "自选股", description = "当前用户的自选股查询与检查")
@RestController
@RequestMapping("/api/user-stocks")
public class UserStockController {

    @Autowired
    private UserStockRepository userStockRepository;

    @Autowired
    private CurrentUserUtil currentUserUtil;

    private User requireLogin() {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            throw new UnauthorizedException();
        }
        return user;
    }

    // 添加自选股
    @Hidden   // 🆕
    @PostMapping("/add")
    public Map<String, Object> addStock(@RequestBody Map<String, Object> request) {
        User user = requireLogin();
        Long userId = user.getId();

        Object stockCodeObj = request.get("stockCode");
        if (stockCodeObj == null) {
            return fail("stockCode 不能为空");
        }
        String stockCode = stockCodeObj.toString();
        String stockName = request.get("stockName") != null
                ? request.get("stockName").toString()
                : stockCode;

        if (userStockRepository.findByUserIdAndStockCode(userId, stockCode).isPresent()) {
            return fail("该股票已在自选列表中");
        }

        UserStock userStock = new UserStock();
        userStock.setUserId(userId);
        userStock.setStockCode(stockCode);
        userStock.setStockName(stockName);
        userStock.setAddedAt(LocalDateTime.now());
        userStockRepository.save(userStock);

        return ok("添加自选股成功", Map.of());
    }

    // 删除自选股
    @Hidden   // 🆕
    @DeleteMapping("/remove")
    public Map<String, Object> removeStock(@RequestParam String stockCode) {
        User user = requireLogin();
        userStockRepository.deleteByUserIdAndStockCode(user.getId(), stockCode);
        return ok("删除自选股成功", Map.of());
    }

    // 查询当前用户所有自选股
    @Operation(
            summary = "自选股列表",
            description = "数据源：user_stocks。按当前 JWT 用户读取自选股列表。"
    )
    @GetMapping("/list")
    public Map<String, Object> listStocks() {
        User user = requireLogin();
        List<UserStock> stocks = userStockRepository.findByUserId(user.getId());
        return ok("ok", stocks);
    }

    // 检查某个股票是否在自选列表中
    @Operation(
            summary = "检查自选股",
            description = "数据源：user_stocks。检查指定股票是否在当前用户自选列表中，返回 exists。"
    )
    @GetMapping("/check")
    public Map<String, Object> checkStock(@RequestParam String stockCode) {
        User user = requireLogin();
        boolean exists = userStockRepository.findByUserIdAndStockCode(
                user.getId(), stockCode).isPresent();

        Map<String, Object> data = new HashMap<>();
        data.put("exists", exists);
        return ok("ok", data);
    }

    private Map<String, Object> ok(String message, Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", message);
        r.put("data", data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", false);
        r.put("message", message);
        r.put("data", null);
        return r;
    }
}
