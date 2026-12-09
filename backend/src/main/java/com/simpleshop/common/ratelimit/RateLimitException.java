package com.simpleshop.common.ratelimit;

/**
 * 触发限流时抛出，由全局异常处理转换为 HTTP 429。
 */
public class RateLimitException extends RuntimeException {

    /**
     * 建议客户端等待的秒数，写入响应头 Retry-After。
     */
    private final long retryAfterSeconds;

    public RateLimitException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
