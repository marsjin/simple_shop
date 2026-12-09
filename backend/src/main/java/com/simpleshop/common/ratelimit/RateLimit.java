package com.simpleshop.common.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流规则。
 * 同一接口可叠加多条规则（如同时按 IP 与手机号限流），任意一条触发即拒绝。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(RateLimits.class)
public @interface RateLimit {

    /**
     * 规则名，参与限流 key 的命名空间，需全局唯一。
     */
    String name();

    /**
     * 窗口内允许的最大请求次数。
     */
    int permits();

    /**
     * 窗口长度（秒）。
     */
    int windowSeconds();

    /**
     * 身份维度，默认按客户端 IP。
     */
    RateLimitScope scope() default RateLimitScope.IP;

    /**
     * SpEL 身份表达式，非空时优先于 {@link #scope()}，例如 "#request.phone"。
     * 表达式取值为空时跳过该条规则（参数合法性由业务校验负责）。
     */
    String identity() default "";
}
