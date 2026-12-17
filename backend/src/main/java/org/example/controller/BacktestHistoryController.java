package org.example.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.exception.UnauthorizedException;
import org.example.model.BacktestHistory;
import org.example.model.User;
import org.example.repository.BacktestHistoryRepository;
import org.example.util.CurrentUserUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "回测记录", description = "当前用户回测记录的保存、查询和删除")
@RestController
@RequestMapping("/api/backtest-history")
public class BacktestHistoryController {

    private static final Logger log = LoggerFactory.getLogger(BacktestHistoryController.class);

    /** 🆕 单次返回行数上限 */
    private static final int MAX_LINES = 6000;

    @Autowired
    private BacktestHistoryRepository repository;

    @Autowired
    private CurrentUserUtil currentUserUtil;

    @Autowired
    private ObjectMapper objectMapper;

    private User requireLogin() {
        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            throw new UnauthorizedException();
        }
        return user;
    }

    @Operation(
            summary = "保存回测记录",
            description = "数据源：backtest_history。需要 JWT 登录；保存回测参数和结果 JSON，按当前用户归属存储。"
    )
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody Map<String, Object> request) {
        User user = requireLogin();

        try {
            String name = request.get("name") != null
                    ? request.get("name").toString()
                    : "未命名回测";

            Object paramsObj = request.get("params");
            Object resultObj = request.get("result");

            if (paramsObj == null) {
                return fail("缺少 params");
            }

            BacktestHistory history = new BacktestHistory();
            history.setUserId(user.getId());
            history.setName(name);
            history.setParams(objectMapper.writeValueAsString(paramsObj));
            history.setResult(resultObj != null
                    ? objectMapper.writeValueAsString(resultObj)
                    : null);
            history.setCreatedAt(LocalDateTime.now());

            repository.save(history);

            Map<String, Object> data = new HashMap<>();
            data.put("id", history.getId());
            return ok("保存成功", data);
        } catch (Exception e) {
            log.error("保存回测记录失败，userId={}: {}", user.getId(), e.getMessage(), e);
            return fail("保存失败：" + e.getMessage());
        }
    }

    /**
     * 🆕 加分页
     *   - 默认 page=1, size=20
     *   - size 最大 100
     */
    @Operation(
            summary = "回测记录列表",
            description = "数据源：backtest_history。只返回当前用户记录，按创建时间倒序分页；page 从 1 开始，size 最大 100。"
    )
    @GetMapping("/list")
    public Map<String, Object> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        User user = requireLogin();

        if (page < 1) page = 1;
        if (size < 1) size = 20;
        if (size > 100) size = 100;

        Pageable pageable = PageRequest.of(page - 1, size);
        List<BacktestHistory> list = repository.findByUserIdOrderByCreatedAtDesc(user.getId(), pageable);
        long total = repository.countByUserId(user.getId());

        List<Map<String, Object>> items = list.stream().map(h -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", h.getId());
            m.put("name", h.getName());
            m.put("params", h.getParams());
            m.put("createdAt", h.getCreatedAt() != null ? h.getCreatedAt().toString() : null);
            return m;
        }).toList();

        Map<String, Object> data = new HashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("page", page);
        data.put("size", size);
        data.put("totalPages", (int) Math.ceil((double) total / size));

        return ok("ok", data);
    }

    @Operation(
            summary = "回测记录详情",
            description = "数据源：backtest_history。返回当前用户的指定记录，并解析 params/result JSON；不存在或不属于当前用户时返回业务失败。"
    )
    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        User user = requireLogin();
        BacktestHistory h = repository.findById(id).orElse(null);
        if (h == null || !h.getUserId().equals(user.getId())) {
            return fail("记录不存在");
        }

        try {
            Map<String, Object> data = new HashMap<>();
            data.put("id", h.getId());
            data.put("name", h.getName());
            data.put("params", objectMapper.readValue(h.getParams(), Map.class));
            if (h.getResult() != null) {
                data.put("result", objectMapper.readValue(h.getResult(), Map.class));
            }
            data.put("createdAt", h.getCreatedAt() != null ? h.getCreatedAt().toString() : null);

            return ok("ok", data);
        } catch (Exception e) {
            log.error("解析回测记录失败，id={}: {}", id, e.getMessage(), e);
            return fail("解析失败：" + e.getMessage());
        }
    }

    @Operation(
            summary = "删除回测记录",
            description = "数据源：backtest_history。删除当前用户自己的记录；不存在或不属于当前用户时返回业务失败。"
    )
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        User user = requireLogin();
        BacktestHistory h = repository.findById(id).orElse(null);
        if (h == null || !h.getUserId().equals(user.getId())) {
            return fail("记录不存在");
        }
        repository.deleteById(id);
        return ok("删除成功", Map.of());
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
