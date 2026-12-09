package com.simpleshop.common.ratelimit;

import org.springframework.stereotype.Service;

/**
 * 限流校验入口：递增计数，超过阈值抛出 {@link RateLimitException}。
 */
@Service
public class RateLimitService {

    private final RateLimitStore rateLimitStore;

    public RateLimitService(RateLimitStore rateLimitStore) {
        this.rateLimitStore = rateLimitStore;
    }

    /**
     * 按规则计数并校验。
     *
     * @param name          规则名，作为 key 命名空间
     * @param identity      身份值（IP / 用户 ID / 手机号等）
     * @param permits       窗口内允许的最大次数
     * @param windowSeconds 窗口长度（秒）
     */
    public void acquire(String name, String identity, int permits, long windowSeconds) {
        String key = "rl:" + name + ":" + identity;
        long count = rateLimitStore.increment(key, windowSeconds);
        if (count > permits) {
            long retryAfter = rateLimitStore.remainingSeconds(key);
            throw new RateLimitException("操作过于频繁，请 " + retryAfter + " 秒后再试", retryAfter);
        }
    }
}
