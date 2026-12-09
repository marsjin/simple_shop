package com.simpleshop.common.ratelimit;

import com.simpleshop.common.IpUtils;
import com.simpleshop.common.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

/**
 * 限流切面：在接口方法执行前按 {@link RateLimit} 规则逐条计数校验。
 */
@Aspect
@Component
public class RateLimitAspect {

    private final ExpressionParser expressionParser = new SpelExpressionParser();

    private final ParameterNameDiscoverer parameterNameDiscoverer =
            new DefaultParameterNameDiscoverer();

    private final RateLimitService rateLimitService;

    public RateLimitAspect(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Around("@annotation(com.simpleshop.common.ratelimit.RateLimit)"
            + " || @annotation(com.simpleshop.common.ratelimit.RateLimits)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        for (RateLimit rule : method.getAnnotationsByType(RateLimit.class)) {
            String identity = resolveIdentity(rule, method, joinPoint.getArgs());
            if (identity != null) {
                rateLimitService.acquire(rule.name(), identity, rule.permits(), rule.windowSeconds());
            }
        }
        return joinPoint.proceed();
    }

    /**
     * 解析限流身份；返回 null 表示该条规则本次不生效（参数缺失或无法定位请求上下文）。
     */
    private String resolveIdentity(RateLimit rule, Method method, Object[] args) {
        if (StringUtils.hasText(rule.identity())) {
            EvaluationContext context = new MethodBasedEvaluationContext(
                    null, method, args, parameterNameDiscoverer);
            Object value = expressionParser.parseExpression(rule.identity()).getValue(context);
            if (value == null || !StringUtils.hasText(String.valueOf(value))) {
                return null;
            }
            return String.valueOf(value).trim();
        }
        if (rule.scope() == RateLimitScope.USER) {
            // 未登录时跳过，登录态校验由 AuthInterceptor 负责
            if (!"USER".equals(UserContext.role())) {
                return null;
            }
            return String.valueOf(UserContext.userId());
        }
        HttpServletRequest request = currentRequest();
        return request == null ? null : IpUtils.clientIp(request);
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servletAttributes
                ? servletAttributes.getRequest() : null;
    }
}
