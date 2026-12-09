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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuthInterceptor.class);

    /**
     * 管理端接口前缀 → 权限码。
     * 采用默认拒绝策略：未登记的前缀一律返回 403，新增模块必须在此显式登记，避免漏配导致越权。
     */
    private static final Map<String, String> PERMISSION_RULES = new LinkedHashMap<>();

    static {
        PERMISSION_RULES.put("/api/admin/inventory-logs", "inventory");
        PERMISSION_RULES.put("/api/admin/inventories", "inventory");
        PERMISSION_RULES.put("/api/admin/products", "product");
        PERMISSION_RULES.put("/api/admin/categories", "category");
        PERMISSION_RULES.put("/api/admin/orders", "order");
        PERMISSION_RULES.put("/api/admin/users", "user");
        PERMISSION_RULES.put("/api/admin/settings", "setting");
        PERMISSION_RULES.put("/api/admin/access-logs", "log");
        PERMISSION_RULES.put("/api/admin/admins", "admin");
        PERMISSION_RULES.put("/api/admin/roles", "role");
        PERMISSION_RULES.put("/api/admin/menus", "role");
    }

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

        // 刷新令牌只能用于换取新的访问令牌，禁止直接访问业务接口
        if (jwtUtil.isRefresh(claims)) {
            return reject(response, 401, "登录凭证无效");
        }
        int tokenVersion = jwtUtil.version(claims);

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
            if (JwtUtil.normalizeVersion(user.getTokenVersion()) != tokenVersion) {
                return reject(response, 401, "登录已失效，请重新登录");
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
            if (JwtUtil.normalizeVersion(admin.getTokenVersion()) != tokenVersion) {
                return reject(response, 401, "登录已失效，请重新登录");
            }
            if (uri.startsWith("/api/admin/me")) {
                return true;
            }
            String permission = requiredPermission(uri);
            if (permission == null) {
                log.warn("管理端接口未登记权限码，已按默认拒绝处理 uri={}", uri);
                return reject(response, 403, "无权限访问该功能");
            }
            if (!permissionService.isSuperAdmin(id)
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

    private boolean isPublic(String uri, String method) {
        if (uri.startsWith("/uploads/")) {
            return true;
        }
        if (uri.startsWith("/api/auth/")) {
            return true;
        }
        // 管理端认证接口（登录、刷新令牌）无需鉴权
        if (uri.startsWith("/api/admin/auth/")) {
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
        for (Map.Entry<String, String> rule : PERMISSION_RULES.entrySet()) {
            if (uri.startsWith(rule.getKey())) {
                return rule.getValue();
            }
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
