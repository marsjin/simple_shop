package com.simpleshop.common.ratelimit;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 本地内存限流存储（固定窗口计数）。
 * 单实例部署可用；多实例部署需替换为 Redis 实现以保证全局一致。
 */
@Component
public class InMemoryRateLimitStore implements RateLimitStore {

    /**
     * key 数量超过该阈值时顺带清理过期项，避免长期运行内存无限增长。
     */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final ConcurrentMap<String, Counter> counters = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, long windowSeconds) {
        long windowMillis = Math.max(1, windowSeconds) * 1000L;
        long now = System.currentTimeMillis();
        Counter updated = counters.compute(key, (k, current) -> {
            if (current == null || current.expireAt <= now) {
                return new Counter(1, now + windowMillis);
            }
            return new Counter(current.count + 1, current.expireAt);
        });
        if (counters.size() > CLEANUP_THRESHOLD) {
            counters.entrySet().removeIf(entry -> entry.getValue().expireAt <= now);
        }
        return updated.count;
    }

    @Override
    public long remainingSeconds(String key) {
        Counter counter = counters.get(key);
        if (counter == null) {
            return 1;
        }
        long remainMillis = counter.expireAt - System.currentTimeMillis();
        return Math.max(1, (remainMillis + 999) / 1000);
    }

    private static final class Counter {

        private final long count;

        private final long expireAt;

        private Counter(long count, long expireAt) {
            this.count = count;
            this.expireAt = expireAt;
        }
    }
}
