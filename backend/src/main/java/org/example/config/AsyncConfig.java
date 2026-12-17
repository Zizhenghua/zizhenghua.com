package org.example.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 回测相关线程池配置
 *
 * 设计原则：
 *   1. 共享线程池，避免每次 new 造成泄漏
 *   2. 线程数可控，避免 DB 连接耗尽
 *   3. 队列有界，避免任务无限堆积
 *   4. 拒绝策略用 CallerRunsPolicy，让提交者自己跑（背压）
 *
 * 两个池：
 *   - backtestExecutor：给 MultiBacktestEngine 用，跑单只股票回测
 *   - autoTuneExecutor：给 AutoTuneService 用，跑参数组合
 *
 * 连接池预算：
 *   - Hikari maximum-pool-size = 20
 *   - backtestExecutor max = 8（每只股票 1 个连接）
 *   - autoTuneExecutor max = 2（每个组合调一次 engine.run，engine 内部再用 backtestExecutor）
 *   - 总计最多 10 个并发回测线程，留 10 个连接给正常 API
 */
@Configuration
public class AsyncConfig {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    /**
     * 单只股票回测线程池
     */
    @Bean("backtestExecutor")
    public ThreadPoolTaskExecutor backtestExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(100);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("backtest-");
        // 拒绝策略：队列满时由提交者线程执行，形成背压
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 优雅关闭：等待任务完成，最多 30 秒
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        log.info("[Async] backtestExecutor 初始化：core={}, max={}, queue={}",
                4, 8, 100);
        return executor;
    }

    /**
     * 参数寻优线程池
     *
     * ⚠️ 并行度不能太大：
     *   - 每个组合会调一次 engine.run()
     *   - engine.run() 内部还会用 backtestExecutor
     *   - 如果 autoTuneExecutor 太大，会嵌套放大
     *   - 建议 1~2，让回测引擎自己并行
     */
    @Bean("autoTuneExecutor")
    public ThreadPoolTaskExecutor autoTuneExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("autotune-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        log.info("[Async] autoTuneExecutor 初始化：core={}, max={}, queue={}",
                1, 2, 50);
        return executor;
    }
}