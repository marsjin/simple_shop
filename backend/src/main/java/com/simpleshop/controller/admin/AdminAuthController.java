package com.simpleshop.controller.admin;

import com.simpleshop.common.BizException;
import com.simpleshop.common.Result;
import com.simpleshop.common.ratelimit.RateLimit;
import com.simpleshop.service.AuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {

    private final AuthService authService;

    public AdminAuthController(AuthService authService) {
        this.authService = authService;
    }

    @RateLimit(name = "admin-login-ip", permits = 5, windowSeconds = 60)
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody AuthService.AdminLoginRequest request) {
        if (request == null) {
            throw new BizException("请填写用户名和密码");
        }
        return Result.ok(authService.adminLogin(request.getUsername(), request.getPassword()));
    }

    @RateLimit(name = "admin-refresh-ip", permits = 30, windowSeconds = 60)
    @PostMapping("/refresh")
    public Result<Map<String, Object>> refresh(@RequestBody AuthService.RefreshRequest request) {
        if (request == null) {
            throw new BizException("缺少刷新令牌");
        }
        return Result.ok(authService.refreshAdmin(request.getRefreshToken()));
    }
}
