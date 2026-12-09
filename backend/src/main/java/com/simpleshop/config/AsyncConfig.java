package com.simpleshop.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 访问日志异步写库线程池。
 * 队列满时直接丢弃并告警，保证日志写入不会拖慢或阻塞业务请求。
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    /**
     * 丢弃计数，用于控制告警频率：每丢弃 100 条打印一次 WARN。
     */
    private final AtomicLong droppedCount = new AtomicLong();

    @Bean("accessLogExecutor")
    public ThreadPoolTaskExecutor accessLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(2000);
        executor.setThreadNamePrefix("access-log-");
        executor.setRejectedExecutionHandler(discardAndWarnHandler());
        // 停机时等待队列中的日志尽量写完，避免重启丢日志
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }

    private RejectedExecutionHandler discardAndWarnHandler() {
        return (Runnable task, ThreadPoolExecutor pool) -> {
            long total = droppedCount.incrementAndGet();
            if (total == 1 || total % 100 == 0) {
                log.warn("访问日志队列已满，累计丢弃 {} 条（队列容量 {}，活跃线程 {}）",
                        total, pool.getQueue().size() + pool.getQueue().remainingCapacity(),
                        pool.getActiveCount());
            }
        };
    }
}
