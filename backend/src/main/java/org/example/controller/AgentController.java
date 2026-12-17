package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.service.AgentToolRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * Agent 工具接口
 *
 * 供 MCP Server 启动时调用，获取工具列表
 */
@Tag(name = "Agent", description = "AI Agent 工具接口（供 MCP Server 调用）")
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    @Autowired
    private AgentToolRegistry toolRegistry;

    @Operation(
            summary = "获取工具列表",
            description = """
                    返回所有可用工具的 JSON Schema 定义（OpenAI Function Calling 格式）。

                    MCP Server 启动时调用此接口，拿到工具列表，注册到 MCP 客户端。
                    """
    )
    @GetMapping("/tools")
    public Map<String, Object> getTools() {
        Map<String, Object> data = new HashMap<>();
        data.put("tools", toolRegistry.getAllTools());
        data.put("version", "1.0.0");
        return ok(data);
    }

    private Map<String, Object> ok(Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("message", "ok");
        r.put("data", data);
        return r;
    }
}