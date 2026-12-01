package com.simpleshop.common;

import com.simpleshop.service.AccessLogService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 接口访问日志：记录每个 /api 请求的方法、路径、入参、出参、状态码、耗时、用户与调用方。
 * 日志同时写入 access.log（带 traceId）与 access_logs 表；写入失败不影响业务请求本身。
 * 认证接口仅记录事件元数据，验证码与 token 一律不写。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class ApiLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiLogFilter.class);

    /** JSON 字段形式的凭据：密码、token、验证码等 */
    private static final Pattern CREDENTIAL_JSON = Pattern.compile(
            "(\"(?:password|oldPassword|newPassword|passwordHash|token|accessToken|refreshToken|code|smsCode|verificationCode|captcha|secret)\"\\s*:\\s*\")[^\"]*(\")",
            Pattern.CASE_INSENSITIVE);

    /** 查询串/表单形式的凭据 */
    private static final Pattern CREDENTIAL_KV = Pattern.compile(
            "([?&](?:password|token|accessToken|refreshToken|code|smsCode|verificationCode|captcha|secret)=)[^&\\s]*",
            Pattern.CASE_INSENSITIVE);

    /** 认证接口日志中的手机号打码 */
    private static final Pattern PHONE = Pattern.compile(
            "(\"phone\"\\s*:\\s*\"|[?&]phone=)(1\\d{2})\\d{4}(\\d{4})");

    /** 单条日志中入参/响应体最大字符数，避免长文本刷屏 */
    private static final int LOG_BODY_LIMIT = 1000;

    private final AccessLogService accessLogService;

    private final JwtUtil jwtUtil;

    public ApiLogFilter(AccessLogService accessLogService, JwtUtil jwtUtil) {
        this.accessLogService = accessLogService;
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader("X-Trace-Id");
        if (!StringUtils.hasText(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        MDC.put("traceId", traceId);

        ContentCachingRequestWrapper cachedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(response);
        long start = System.currentTimeMillis();
        try {
            filterChain.doFilter(cachedRequest, cachedResponse);
        } finally {
            try {
                saveLog(cachedRequest, cachedResponse, System.currentTimeMillis() - start);
            } catch (Exception e) {
                log.warn("访问日志写入失败 uri={}", request.getRequestURI(), e);
            } finally {
                MDC.remove("traceId");
            }
            cachedResponse.copyBodyToResponse();
        }
    }

    private void saveLog(ContentCachingRequestWrapper request, ContentCachingResponseWrapper response,
                         long duration) {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        String caller = StringUtils.hasText(request.getHeader("X-Caller"))
                ? request.getHeader("X-Caller") : "h5";
        String contentType = response.getContentType();
        String rawResponse = "";
        if (contentType == null || contentType.contains("json") || contentType.contains("text")) {
            rawResponse = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        }
        String requestBody = new String(request.getContentAsByteArray(), StandardCharsets.UTF_8);

        Long userId = null;
        Long adminId = null;
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                Claims claims = jwtUtil.parse(authorization.substring(7).trim());
                Long id = Long.valueOf(claims.getSubject());
                if ("ADMIN".equals(claims.get("role", String.class))) {
                    adminId = id;
                } else {
                    userId = id;
                }
            } catch (Exception ignored) {
                // token 无效时仍记录请求
            }
        }

        boolean authEndpoint = uri.startsWith("/api/auth/");
        String params;
        String responseBody;
        if (authEndpoint) {
            // 认证接口：验证码与登录 token 即便未被正则命中也一律不写入
            params = "";
            responseBody = "";
            log.info("{} {} {} {}ms ip={} caller={} phone={} user={} admin={} [auth event, credentials omitted]",
                    method, uri, response.getStatus(), duration, IpUtils.clientIp(request), caller,
                    maskedPhone(request.getQueryString(), requestBody), userId, adminId);
        } else {
            params = buildParams(request.getQueryString(), requestBody);
            responseBody = maskSensitive(rawResponse);
            log.info("{} {} {} {}ms user={} admin={} caller={} params={} response={}",
                    method, uri, response.getStatus(), duration, userId, adminId, caller,
                    cut(params, LOG_BODY_LIMIT), cut(responseBody, LOG_BODY_LIMIT));
        }

        accessLogService.recordApi(uri.startsWith("/api/admin") ? "ADMIN" : "FRONTEND",
                method, uri, params, responseBody, response.getStatus(), duration,
                userId, adminId, IpUtils.clientIp(request), request.getHeader("User-Agent"));
    }

    private String buildParams(String queryString, String requestBody) {
        StringBuilder builder = new StringBuilder();
        if (StringUtils.hasText(queryString)) {
            builder.append(maskSensitive(queryString));
        }
        if (StringUtils.hasText(requestBody)) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(maskSensitive(requestBody));
        }
        return builder.toString();
    }

    private String maskSensitive(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return CREDENTIAL_KV.matcher(CREDENTIAL_JSON.matcher(text).replaceAll("$1***$2"))
                .replaceAll("$1***");
    }

    private String maskedPhone(String... texts) {
        for (String text : texts) {
            if (StringUtils.hasText(text)) {
                Matcher matcher = PHONE.matcher(text);
                if (matcher.find()) {
                    return matcher.group(2) + "****" + matcher.group(3);
                }
            }
        }
        return "-";
    }

    private String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() > max ? text.substring(0, max) : text;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (!uri.startsWith("/api/")) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // 避免日志接口自身产生日志噪音与递归
        return uri.startsWith("/api/logs/page-view") || uri.startsWith("/api/admin/access-logs");
    }
}
