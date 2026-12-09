package com.simpleshop.common.ratelimit;

/**
 * 限流计数器存储抽象。
 * 当前为单机内存实现；多实例部署时新增 Redis 实现（INCR + EXPIRE 原子脚本）即可替换，业务代码无需改动。
 */
public interface RateLimitStore {

    /**
     * 在指定窗口内自增计数并返回自增后的值；key 首次出现或窗口已过期时重新开始计数。
     *
     * @param key           限流 key
     * @param windowSeconds 窗口长度（秒）
     * @return 当前窗口内的累计次数
     */
    long increment(String key, long windowSeconds);

    /**
     * 返回 key 当前窗口的剩余秒数，最少 1。
     */
    long remainingSeconds(String key);
}
