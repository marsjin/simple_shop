package com.simpleshop.common;

import com.simpleshop.service.AccessLogService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * 接口访问日志：记录每个 /api 请求的入参（查询参数 + 请求体）与出参（响应体）。
 * 日志写入失败不影响业务请求本身。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class ApiLogFilter extends OncePerRequestFilter {

    private static final Pattern PASSWORD = Pattern.compile(
            "(\"(?:password|oldPassword|newPassword|passwordHash|token|code|smsCode)\"\\s*:\\s*\")[^\"]*(\")");

    private final AccessLogService accessLogService;

    private final JwtUtil jwtUtil;

    public ApiLogFilter(AccessLogService accessLogService, JwtUtil jwtUtil) {
        this.accessLogService = accessLogService;
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        ContentCachingRequestWrapper cachedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(response);
        long start = System.currentTimeMillis();
        try {
            filterChain.doFilter(cachedRequest, cachedResponse);
        } finally {
            try {
                saveLog(cachedRequest, cachedResponse, System.currentTimeMillis() - start);
            } catch (Exception ignored) {
                // 日志记录失败不影响业务
            }
            cachedResponse.copyBodyToResponse();
        }
    }

    private void saveLog(ContentCachingRequestWrapper request, ContentCachingResponseWrapper response,
                         long duration) {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        String contentType = response.getContentType();
        String responseBody = "";
        if (contentType == null || contentType.contains("json") || contentType.contains("text")) {
            responseBody = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        }
        String requestBody = new String(request.getContentAsByteArray(), StandardCharsets.UTF_8);
        String params = buildParams(request.getQueryString(), requestBody);
        String source = uri.startsWith("/api/admin") ? "ADMIN" : "FRONTEND";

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

        accessLogService.recordApi(source, method, uri, params, responseBody,
                response.getStatus(), duration, userId, adminId,
                IpUtils.clientIp(request), request.getHeader("User-Agent"));
    }

    private String buildParams(String queryString, String requestBody) {
        StringBuilder builder = new StringBuilder();
        if (StringUtils.hasText(queryString)) {
            // 查询串同样可能携带凭证，先整体脱敏再落库。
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

    private String maskSensitive(String body) {
        return PASSWORD.matcher(body).replaceAll("$1***$2");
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
        if (uri.startsWith("/api/logs/page-view") || uri.startsWith("/api/admin/access-logs")) {
            return true;
        }
        // 认证相关接口（登录、验证码）含凭证，整段不记录
        return uri.startsWith("/api/auth/");
    }
}
