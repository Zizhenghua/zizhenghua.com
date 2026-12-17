package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.example.dto.BacktestRequest;
import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.Map;

@Tag(name = "回测", description = "单股回测")
@RestController
@RequestMapping("/api/backtest")
public class BacktestController {

    @Autowired
    private MultiBacktestEngine engine;

    /**
     * 单股回测：内部转为 MultiBacktestEngine
     * 返回统一 { success, message, data } 结构
     */
    @Operation(
            summary = "单股回测",
            description = "数据源：history、adj_factor、stk_limit，以及可选的大盘指数数据。内部转为 MultiBacktestEngine，默认使用 VOLUME_BREAKOUT 策略；固定初始资金 100 万，使用请求中的止盈止损和大盘过滤参数。"
    )
    @PostMapping("/run")
    public Map<String, Object> runBacktest(@Valid @RequestBody BacktestRequest request) {
        if (request.getCode() == null || request.getCode().trim().isEmpty()) {
            return Map.of("success", false, "message", "股票代码不能为空");
        }

        MultiBacktestRequest multiReq = new MultiBacktestRequest();
        multiReq.setCodes(Collections.singletonList(request.getCode()));
        multiReq.setStartDate(request.getStartDate());
        multiReq.setEndDate(request.getEndDate());
        // 单股回测默认用放量突破策略，和原 BacktestService 逻辑接近
        multiReq.setStrategyTypes(Collections.singletonList("VOLUME_BREAKOUT"));
        multiReq.setCombinationMode("OR");
        multiReq.setPositionRatio(1.0);
        multiReq.setStopLoss(request.getStopLoss());
        multiReq.setTakeProfit(request.getTakeProfit());
        multiReq.setInitialCapital(1000000);

        // 🆕 大盘过滤器：从请求透传
        multiReq.setEnableMarketFilter(request.isEnableMarketFilter());
        multiReq.setMarketIndexCode(request.getMarketIndexCode());

        multiReq.setCommissionRate(0.0003);
        multiReq.setSlippage(0.001);
        multiReq.setStampTax(0.001);

        MultiBacktestResult result = engine.run(multiReq);

        if (result == null || result.getResults() == null || result.getResults().isEmpty()) {
            return Map.of("success", false, "message", "数据不足，无法回测");
        }

        // 取第一只股票的结果作为单股回测结果
        MultiBacktestResult.SingleBacktestResult single = result.getResults().get(0);

        return Map.of(
                "success", true,
                "message", "回测完成",
                "data", single
        );
    }
}
