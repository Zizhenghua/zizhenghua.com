package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.example.dto.MultiBacktestRequest;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "回测", description = "多股回测与多策略组合")
@RestController
@RequestMapping("/api/multi-backtest")
public class MultiBacktestController {

    @Autowired
    private MultiBacktestEngine engine;

    @Operation(
            summary = "多股回测",
            description = "数据源：history、adj_factor、stk_limit，以及可选的大盘指数数据。支持多只股票、多策略和 AND/OR 组合；每只股票并行执行，指数不参与复权。"
    )
    @PostMapping("/run")
    public MultiBacktestResult run(@Valid @RequestBody MultiBacktestRequest request) {
        return engine.run(request);
    }
}
