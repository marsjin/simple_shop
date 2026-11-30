package com.simpleshop.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.User;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.UserMapper;
import com.simpleshop.service.PermissionService;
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

    private final AdminMapper adminMapper;

    private final UserMapper userMapper;

    private final PermissionService permissionService;

    public AuthInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper,
                           AdminMapper adminMapper, UserMapper userMapper,
                           PermissionService permissionService) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
        this.adminMapper = adminMapper;
        this.userMapper = userMapper;
        this.permissionService = permissionService;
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

        // 顾客账号每次请求实时校验状态：禁用后立即失效已签发的 JWT。
        // 放在角色分支之前，订单、地址、上传等所有用户接口统一生效。
        if ("USER".equals(role)) {
            User user = userMapper.selectById(id);
            boolean disabled = user == null
                    || (user.getStatus() != null && user.getStatus() == 0)
                    || (user.getDeleted() != null && user.getDeleted() == 1);
            if (disabled) {
                return reject(response, 401, "账号不可用，请重新登录");
            }
        }

        if (uri.startsWith("/api/admin/")) {
            if (!"ADMIN".equals(role)) {
                return reject(response, 403, "无权限访问");
            }
            Admin admin = adminMapper.selectById(id);
            if (admin == null || (admin.getStatus() != null && admin.getStatus() == 0)) {
                return reject(response, 403, "账号已被禁用");
            }
            if (uri.startsWith("/api/admin/me")) {
                return true;
            }
            String permission = requiredPermission(uri);
            if (permission != null && !permissionService.isSuperAdmin(id)
                    && !permissionService.permissions(id).contains(permission)) {
                return reject(response, 403, "无权限访问该功能");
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

    private boolean isPublic(String uri, String method) {        if (uri.startsWith("/uploads/")) {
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

    private String requiredPermission(String uri) {
        if (uri.startsWith("/api/admin/inventory-logs")) {
            return "inventory";
        }
        if (uri.startsWith("/api/admin/inventories")) {
            return "inventory";
        }
        if (uri.startsWith("/api/admin/products")) {
            return "product";
        }
        if (uri.startsWith("/api/admin/categories")) {
            return "category";
        }
        if (uri.startsWith("/api/admin/orders")) {
            return "order";
        }
        if (uri.startsWith("/api/admin/users")) {
            return "user";
        }
        if (uri.startsWith("/api/admin/settings")) {
            return "setting";
        }
        if (uri.startsWith("/api/admin/access-logs")) {
            return "log";
        }
        if (uri.startsWith("/api/admin/admins")) {
            return "admin";
        }
        if (uri.startsWith("/api/admin/roles") || uri.startsWith("/api/admin/menus")) {
            return "role";
        }
        return null;
    }

    private boolean reject(HttpServletResponse response, int code, String msg) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, msg)));
        return false;
    }
}
