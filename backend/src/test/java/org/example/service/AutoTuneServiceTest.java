package org.example.service;

import org.example.dto.AutoTuneRequest;
import org.example.dto.AutoTuneResult;
import org.example.dto.MultiBacktestResult;
import org.example.service.backtest.MultiBacktestEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * AutoTuneService 单元测试
 *
 * 🆕 修复：
 *   - AutoTuneService 依赖 autoTuneExecutor（ThreadPoolTaskExecutor）
 *   - 原来测试里没 mock，executor 是 null，CompletableFuture.supplyAsync 抛 NPE
 *   - 现在 @BeforeEach 里初始化一个真实的 ThreadPoolTaskExecutor
 *     （比 mock 更接近生产，且线程池很小，不会拖慢测试）
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AutoTuneServiceTest {

    @Mock
    private MultiBacktestEngine engine;

    @InjectMocks
    private AutoTuneService autoTuneService;

    /** 🆕 真实的线程池，用来替换 @Autowired 的 executor */
    private ThreadPoolTaskExecutor executor;

    @BeforeEach
    void setUp() throws Exception {
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("autotune-test-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();

        // 用反射把 executor 注入 autoTuneService
        // （@InjectMocks 不会自动注入 @Autowired + @Qualifier 的字段）
        var field = AutoTuneService.class.getDeclaredField("executor");
        field.setAccessible(true);
        field.set(autoTuneService, executor);
    }

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    /**
     * 构造一个 mock 的 MultiBacktestResult
     */
    private MultiBacktestResult mockResult(String code, double returnPct,
                                           double winRate, double maxDrawdown,
                                           int tradeCount) {
        MultiBacktestResult.SingleBacktestResult single = new MultiBacktestResult.SingleBacktestResult();
        single.setCode(code);
        single.setName(code);
        single.setStrategyReturn(returnPct);
        single.setWinRate(winRate);
        single.setMaxDrawdown(maxDrawdown);
        single.setTradeCount(tradeCount);

        MultiBacktestResult result = new MultiBacktestResult();
        result.setResults(List.of(single));
        return result;
    }

    /**
     * 基础：网格搜索产生正确的组合数
     * 止损 [-10, 0] 步长 2 → 6 个
     * 止盈 [0, 20] 步长 5 → 5 个
     * 总共 30 个组合
     */
    @Test
    void testGridSearchGeneratesAllCombos() {
        when(engine.run(any())).thenReturn(
                mockResult("600519", 15, 60, 10, 5)
        );

        AutoTuneRequest req = new AutoTuneRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyType("MA_CROSS");
        req.setPositionRatio(1.0);
        req.setMinStopLoss(-10);
        req.setMaxStopLoss(0);
        req.setStepStopLoss(2);
        req.setMinTakeProfit(0);
        req.setMaxTakeProfit(20);
        req.setStepTakeProfit(5);
        req.setOptimizeTarget("RETURN");

        AutoTuneResult result = autoTuneService.runTune(req);

        assertNotNull(result);
        assertEquals(30, result.getAllResults().size());
        assertNotNull(result.getBest());
    }

    /**
     * 优化目标 RETURN：最高收益被选为 best
     */
    @Test
    void testOptimizeTargetReturn() {
        when(engine.run(any())).thenReturn(
                mockResult("600519", 20, 60, 10, 5)
        );

        AutoTuneRequest req = new AutoTuneRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyType("MA_CROSS");
        req.setPositionRatio(1.0);
        req.setMinStopLoss(-10);
        req.setMaxStopLoss(0);
        req.setStepStopLoss(5);
        req.setMinTakeProfit(0);
        req.setMaxTakeProfit(10);
        req.setStepTakeProfit(5);
        req.setOptimizeTarget("RETURN");

        AutoTuneResult result = autoTuneService.runTune(req);

        assertNotNull(result.getBest());
        assertEquals(20, result.getBest().getStrategyReturn(), 0.01);
    }

    /**
     * 优化目标非 RETURN：按 收益/回撤 排序
     */
    @Test
    void testOptimizeTargetSharpe() {
        when(engine.run(any())).thenReturn(
                mockResult("600519", 15, 60, 5, 5)
        );

        AutoTuneRequest req = new AutoTuneRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyType("MA_CROSS");
        req.setPositionRatio(1.0);
        req.setMinStopLoss(-10);
        req.setMaxStopLoss(0);
        req.setStepStopLoss(5);
        req.setMinTakeProfit(0);
        req.setMaxTakeProfit(10);
        req.setStepTakeProfit(5);
        req.setOptimizeTarget("SHARPE");

        AutoTuneResult result = autoTuneService.runTune(req);

        assertNotNull(result.getBest());
    }

    /**
     * 引擎返回空结果：不应崩溃
     */
    @Test
    void testEmptyEngineResult() {
        when(engine.run(any())).thenReturn(new MultiBacktestResult());

        AutoTuneRequest req = new AutoTuneRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyType("MA_CROSS");
        req.setPositionRatio(1.0);
        req.setMinStopLoss(-10);
        req.setMaxStopLoss(0);
        req.setStepStopLoss(5);
        req.setMinTakeProfit(0);
        req.setMaxTakeProfit(10);
        req.setStepTakeProfit(5);
        req.setOptimizeTarget("RETURN");

        AutoTuneResult result = autoTuneService.runTune(req);

        assertNotNull(result);
        assertTrue(result.getAllResults().isEmpty());
        assertNull(result.getBest());
    }

    /**
     * 步长为 0：应该抛 IllegalArgumentException，而不是死循环
     */
    @Test
    void testZeroStep() {
        AutoTuneRequest req = new AutoTuneRequest();
        req.setCodes(Collections.singletonList("600519"));
        req.setStartDate("2021-01-01");
        req.setEndDate("2024-12-31");
        req.setStrategyType("MA_CROSS");
        req.setPositionRatio(1.0);
        req.setMinStopLoss(0);
        req.setMaxStopLoss(0);
        req.setStepStopLoss(0);   // 0 步长
        req.setMinTakeProfit(0);
        req.setMaxTakeProfit(0);
        req.setStepTakeProfit(0);

        // 应该抛 IllegalArgumentException，而不是死循环
        assertThrows(IllegalArgumentException.class,
                () -> autoTuneService.runTune(req));
    }
}
