package com.simpleshop.controller;

import com.simpleshop.common.JwtUtil;
import com.simpleshop.common.Result;
import com.simpleshop.service.AccessLogService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/logs")
public class LogController {

    private final AccessLogService accessLogService;

    private final JwtUtil jwtUtil;

    public LogController(AccessLogService accessLogService, JwtUtil jwtUtil) {
        this.accessLogService = accessLogService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/page-view")
    public Result<Void> pageView(@RequestBody PageViewRequest body, HttpServletRequest request) {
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
                // 未登录访问也记录，仅缺少用户标识
            }
        }
        accessLogService.record(body.getSource(), body.getPath(), body.getTitle(), userId, adminId,
                clientIp(request), request.getHeader("User-Agent"), request.getHeader("Referer"));
        return Result.ok();
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }

    @Data
    public static class PageViewRequest {
        private String source;
        private String path;
        private String title;
    }
}
