package com.simpleshop.common.ratelimit;

/**
 * 限流身份维度。
 */
public enum RateLimitScope {

    /**
     * 按客户端 IP 限流。
     */
    IP,

    /**
     * 按登录用户限流。
     */
    USER
}
