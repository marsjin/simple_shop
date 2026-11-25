package com.simpleshop.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    private final ObjectMapper objectMapper;

    public AuthInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String uri = request.getRequestURI();
        String method = request.getMethod().toUpperCase();

        if ("OPTIONS".equals(method) || isPublic(uri, method)) {
            return true;
        }

        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return reject(response, 401, "请先登录");
        }

        Claims claims;
        try {
            claims = jwtUtil.parse(authorization.substring(7).trim());
        } catch (Exception e) {
            return reject(response, 401, "登录已过期，请重新登录");
        }

        Long id;
        try {
            id = Long.valueOf(claims.getSubject());
        } catch (Exception e) {
            return reject(response, 401, "登录凭证无效");
        }
        String role = claims.get("role", String.class);
        UserContext.set(id, role);

        if (uri.startsWith("/api/admin/")) {
            if (!"ADMIN".equals(role)) {
                return reject(response, 403, "无权限访问");
            }
            return true;
        }

        if ("/api/upload".equals(uri)) {
            if (!"USER".equals(role) && !"ADMIN".equals(role)) {
                return reject(response, 403, "无权限访问");
            }
            return true;
        }

        if (!"USER".equals(role)) {
            return reject(response, 403, "无权限访问");
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private boolean isPublic(String uri, String method) {
        if (uri.startsWith("/uploads/")) {
            return true;
        }
        if (uri.startsWith("/api/auth/")) {
            return true;
        }
        if ("/api/admin/auth/login".equals(uri)) {
            return true;
        }
        if ("GET".equals(method) && uri.startsWith("/api/products")) {
            return true;
        }
        if ("GET".equals(method) && "/api/categories".equals(uri)) {
            return true;
        }
        if ("POST".equals(method) && "/api/logs/page-view".equals(uri)) {
            return true;
        }
        return "GET".equals(method) && "/api/settings/public".equals(uri);
    }

    private boolean reject(HttpServletResponse response, int code, String msg) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, msg)));
        return false;
    }
}
