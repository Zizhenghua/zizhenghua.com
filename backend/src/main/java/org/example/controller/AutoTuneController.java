package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.example.dto.AutoTuneRequest;
import org.example.dto.AutoTuneResult;
import org.example.service.AutoTuneService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 参数自动寻优
 *
 * ⚠️ 组合数上限由 AutoTuneService 内部控制（MAX_COMBOS = 10000）
 *    - 超过上限会抛 IllegalArgumentException，被 GlobalExceptionHandler 转成 400
 */
@Tag(name = "参数自动寻优", description = "网格搜索最佳止损/止盈")
@RestController
@RequestMapping("/api/auto-tune")
public class AutoTuneController {

    @Autowired
    private AutoTuneService autoTuneService;

    @Operation(
            summary = "运行参数寻优",
            description = """
                    网格搜索最佳止损/止盈参数。
                    
                    ⚠️ 限制：
                    - 参数组合数上限 10000，超过会返回 400
                    - 单个组合超时 30 秒，超时会跳过
                    - 并行度由服务端控制，用户无需关心
                    
                    单位约定：
                    - stopLoss 为负数或 0（如 -5 表示跌 5% 止损）
                    - takeProfit 为正数或 0（如 10 表示涨 10% 止盈）
                    """
    )
    @PostMapping("/run")
    public AutoTuneResult runTune(@Valid @RequestBody AutoTuneRequest request) {
        return autoTuneService.runTune(request);
    }
}
